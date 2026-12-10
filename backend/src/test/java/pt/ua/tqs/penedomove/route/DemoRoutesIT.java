package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class DemoRoutesIT {

    @Autowired
    private ScenicRouteService service;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void aFullyChargedBikeAtTheDemoHubIsOfferedTheViewpointFirst() {
        // Testa: os percursos de demo (V13) funcionam do princípio ao fim a partir do HUB-01.
        // Como: base de dados real com as migrações; bicicleta nova no HUB-01 com 100 % de bateria.
        // Espera: três percursos, o primeiro até Pedras Salgadas, por Nuzedo e pelo miradouro.
        var fixtures= new Fixtures(jdbc);
        var bike= fixtures.vehicle(Fixtures.DEMO_CLIENT, "HUB-01", "E_BIKE", "AVAILABLE");
        fixtures.battery(bike, 100);

        var routes= service.suggest(Fixtures.emailOf(fixtures.user()), bike);

        assertThat(routes).hasSize(3);
        assertThat(routes.getFirst().endHubCode()).isEqualTo("HUB-02");
        assertThat(routes.getFirst().pointsOfInterest()).extracting(PointOfInterest::name).containsExactly(
                "Aldeia de Nuzedo", "Miradouro da encosta da Padrela", "Parque de Pedras Salgadas");
    }

    @Test
    void everyApprovedDemoPathStaysInsideTheDemoZone() {
        // Testa: seguir um percurso de demo não gera um alerta de saída da zona.
        // Como: base de dados real; conta os caminhos aprovados que não cabem na zona da Demo Municipality.
        // Espera: zero.
        var outside= jdbc.sql("""
                SELECT count(*) FROM path_segment s
                WHERE s.approved AND NOT EXISTS (
                    SELECT 1 FROM restricted_zone z
                    WHERE z.client_id = '11111111-1111-1111-1111-111111111111' AND z.removed_at IS NULL
                      AND ST_Within(s.geom, z.area))""").query(Long.class).single();

        assertThat(outside).isZero();
    }
}
