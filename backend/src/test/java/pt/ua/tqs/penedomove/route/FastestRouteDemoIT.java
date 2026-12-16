package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class FastestRouteDemoIT {

    private static final Location IN_PEDRAS_SALGADAS= new Location(41.5425, -7.6050);

    @Autowired
    private FastestRouteService service;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String user;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        user= Fixtures.emailOf(fixtures.user());
    }

    @Test
    void theEcopistaIsTheFastestWayToPedrasSalgadas() {
        // Testa: com os caminhos de demo, o mais rápido não é o mais interessante.
        // Como: base de dados real com as migrações; bicicleta a 100 % no HUB-01, destino em Pedras Salgadas.
        // Espera: dois percursos até ao HUB-02; primeiro a Ecopista e depois o do miradouro, mais lento.
        var bike= fixtures.vehicle(Fixtures.DEMO_CLIENT, "HUB-01", "E_BIKE", "AVAILABLE");
        fixtures.battery(bike, 100);

        var routes= service.suggest(user, bike, IN_PEDRAS_SALGADAS);

        assertThat(routes).extracting(SuggestedRoute::endHubCode).containsExactly("HUB-02", "HUB-02");
        assertThat(routes.getFirst().pointsOfInterest()).extracting(PointOfInterest::name)
                .containsExactly("Aldeia de Nuzedo", "Parque de Pedras Salgadas");
        assertThat(routes.getFirst().estimatedMinutes()).isLessThan(routes.getLast().estimatedMinutes());
    }

    @Test
    void aBikeAlreadyAtTheClosestHubNeedsNoRoute() {
        // Testa: quem já está no hub mais perto do destino não recebe uma volta.
        // Como: base de dados real; bicicleta no HUB-02 e destino em Pedras Salgadas.
        // Espera: lista vazia.
        var bike= fixtures.vehicle(Fixtures.DEMO_CLIENT, "HUB-02", "E_BIKE", "AVAILABLE");
        fixtures.battery(bike, 100);

        assertThat(service.suggest(user, bike, IN_PEDRAS_SALGADAS)).isEmpty();
    }
}
