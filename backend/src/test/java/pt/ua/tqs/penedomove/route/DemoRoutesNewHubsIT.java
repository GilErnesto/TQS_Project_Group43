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
class DemoRoutesNewHubsIT {

    private static final Location AT_HUB_01= new Location(41.5006, -7.6447);
    private static final Location AT_HUB_02= new Location(41.5420, -7.6030);

    @Autowired
    private ScenicRouteService scenic;

    @Autowired
    private FastestRouteService fastest;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String user;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        user= Fixtures.emailOf(fixtures.user());
    }

    private String chargedBikeAt(String hubCode) {
        var bike= fixtures.vehicle(Fixtures.DEMO_CLIENT, hubCode, "E_BIKE", "AVAILABLE");
        fixtures.battery(bike, 100);
        return bike;
    }

    @Test
    void everyDemoHubIsTheEndOfAnApprovedPath() {
        // Testa: nenhum hub demo fica sem caminho, senão não há percursos a partir dele.
        // Como: base de dados real com as migrações; conta os hubs HUB-01 a HUB-05 sem ponta de caminho aprovado a 25 m.
        // Espera: zero hubs sem caminho.
        var isolated= jdbc.sql("""
                SELECT count(*) FROM hub h
                WHERE h.code IN ('HUB-01', 'HUB-02', 'HUB-03', 'HUB-04', 'HUB-05') AND NOT EXISTS (
                    SELECT 1 FROM path_segment s
                    WHERE s.approved
                      AND (ST_DWithin(CAST(ST_StartPoint(s.geom) AS geography), CAST(h.location AS geography), 25)
                        OR ST_DWithin(CAST(ST_EndPoint(s.geom) AS geography), CAST(h.location AS geography), 25)))
                """).query(Long.class).single();

        assertThat(isolated).isZero();
    }

    @Test
    void aBikeAtHub03IsOfferedARouteBesideTheCastle() {
        // Testa: o HUB-03 (Bornes de Aguiar) tem percursos panorâmicos.
        // Como: base de dados real; bicicleta a 100 % no HUB-03.
        // Espera: há percursos e o primeiro passa pelo Castelo de Aguiar da Pena.
        var routes= scenic.suggest(user, chargedBikeAt("HUB-03"));

        assertThat(routes).isNotEmpty();
        assertThat(routes.getFirst().pointsOfInterest()).extracting(PointOfInterest::name)
                .contains("Castelo de Aguiar da Pena");
    }

    @Test
    void aBikeAtHub04IsOfferedARouteThroughParadaDeAguiar() {
        // Testa: o HUB-04 (Sabroso de Aguiar) tem percursos panorâmicos.
        // Como: base de dados real; bicicleta a 100 % no HUB-04.
        // Espera: há percursos e o primeiro passa por Parada de Aguiar.
        var routes= scenic.suggest(user, chargedBikeAt("HUB-04"));

        assertThat(routes).isNotEmpty();
        assertThat(routes.getFirst().pointsOfInterest()).extracting(PointOfInterest::name)
                .contains("Parada de Aguiar");
    }

    @Test
    void aBikeAtHub05IsOfferedARouteToPedrasSalgadas() {
        // Testa: o HUB-05 (Soutelo de Aguiar) tem percursos panorâmicos.
        // Como: base de dados real; bicicleta a 100 % no HUB-05.
        // Espera: há percursos e o primeiro passa pelo Parque de Pedras Salgadas, ao fim do caminho do HUB-05.
        var routes= scenic.suggest(user, chargedBikeAt("HUB-05"));

        assertThat(routes).isNotEmpty();
        assertThat(routes.getFirst().pointsOfInterest()).extracting(PointOfInterest::name)
                .contains("Parque de Pedras Salgadas");
    }

    @Test
    void theFastestWayFromTheNewHubsReachesTheNetwork() {
        // Testa: os percursos mais rápidos também saem dos hubs novos.
        // Como: base de dados real; bicicletas a 100 % no HUB-03, HUB-04 e HUB-05 com destino num hub da rede.
        // Espera: o HUB-03 e o HUB-04 chegam ao HUB-01 e o HUB-05 chega ao HUB-02.
        assertThat(fastest.suggest(user, chargedBikeAt("HUB-03"), AT_HUB_01)).isNotEmpty()
                .allSatisfy(route -> assertThat(route.endHubCode()).isEqualTo("HUB-01"));
        assertThat(fastest.suggest(user, chargedBikeAt("HUB-04"), AT_HUB_01)).isNotEmpty()
                .allSatisfy(route -> assertThat(route.endHubCode()).isEqualTo("HUB-01"));
        assertThat(fastest.suggest(user, chargedBikeAt("HUB-05"), AT_HUB_02)).isNotEmpty()
                .allSatisfy(route -> assertThat(route.endHubCode()).isEqualTo("HUB-02"));
    }
}
