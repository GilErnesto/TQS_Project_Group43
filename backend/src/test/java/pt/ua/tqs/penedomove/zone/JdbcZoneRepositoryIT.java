package pt.ua.tqs.penedomove.zone;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcZoneRepositoryIT {

    private static final String SQUARE= """
            {"type":"Polygon","coordinates":[[[-8.70,40.60],[-8.60,40.60],[-8.60,40.70],[-8.70,40.70],[-8.70,40.60]]]}""";

    @Autowired
    private ZoneRepository zones;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Zone Repo Org");
    }

    @Test
    void polygonsAndMultiPolygonsAreValidAreas() {
        // Testa: que validArea aceita um Polygon e um MultiPolygon bem formados.
        // Como: base de dados real; valida um quadrado de coordenadas 40.6 a 40.7 e um MultiPolygon com dois quadrados.
        // Espera: ambas as áreas devolvem true.
        assertThat(zones.validArea(SQUARE)).isTrue();
        assertThat(zones.validArea("""
                {"type":"MultiPolygon","coordinates":[[[[0,0],[1,0],[1,1],[0,1],[0,0]]],[[[2,2],[3,2],[3,3],[2,3],[2,2]]]]}"""))
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings= {
        "{\"type\":\"LineString\",\"coordinates\":[[0,0],[1,1]]}",
        "{\"type\":\"Point\",\"coordinates\":[0,0]}",
        "{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[1,1],[1,0],[0,1],[0,0]]]}",
        "{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[1,0],[1,1]]]}",
        "{not json"
    })
    void otherShapesBrokenPolygonsAndGarbageAreNotValidAreas(String area) {
        // Testa: que outras geometrias, polígonos inválidos e texto que não é JSON não são áreas válidas.
        // Como: base de dados real; repete para cada área inválida da lista (geometrias, polígonos e JSON errados).
        // Espera: validArea devolve false em todos os casos.
        assertThat(zones.validArea(area)).isFalse();
    }

    @Test
    void addedZoneIsStoredAsAMultiPolygonOfItsClient() {
        // Testa: que uma zona guardada fica associada ao cliente e que a área volta como MultiPolygon.
        // Como: base de dados real; adiciona a zona "Centro" com o quadrado SQUARE e procura-a pelo id.
        // Espera: a zona tem o cliente, o nome "Centro" e uma área MultiPolygon com coordenadas -8.7 e 40.6.
        var id= Fixtures.uuid();

        zones.add(id, client, "Centro", SQUARE);

        assertThat(zones.find(id)).hasValueSatisfying(zone -> {
            assertThat(zone.clientId()).isEqualTo(client);
            assertThat(zone.name()).isEqualTo("Centro");
            assertThat(zone.area().toString()).contains("\"MultiPolygon\"").contains("-8.7").contains("40.6");
        });
    }

    @Test
    void removedZonesAreHiddenAndListsAreOfOneClient() {
        // Testa: que zonas removidas somem das listagens e consultas, e que a lista é só do cliente pedido.
        // Como: base de dados real; cria duas zonas do cliente e uma de outro, marca uma como removida e consulta.
        // Espera: findAll do cliente devolve só a zona mantida; find da removida e de "not-a-uuid" ficam vazios.
        var kept= fixtures.zone(client, "Kept", 0, 0, 1, 1);
        var removed= fixtures.zone(client, "Removed", 2, 2, 3, 3);
        fixtures.zone(fixtures.client("Other Zone Org"), "Other", 0, 0, 1, 1);

        zones.markRemoved(removed, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(zones.findAll(client)).extracting(Zone::id).containsExactly(kept);
        assertThat(zones.find(removed)).isEmpty();
        assertThat(zones.find("not-a-uuid")).isEmpty();
    }

    @Test
    void positionInsideAnyZoneIsInside() {
        // Testa: que uma posição dentro de qualquer zona ativa do cliente conta como dentro.
        // Como: base de dados real; cria as zonas West (0 a 1) e East (2 a 3) e verifica o ponto (0.5, 2.5).
        // Espera: check devolve ZoneCheck(true, true, null), sem zona mais próxima.
        fixtures.zone(client, "West", 0, 0, 1, 1);
        fixtures.zone(client, "East", 2, 0, 3, 1);

        assertThat(zones.check(client, 0.5, 2.5)).isEqualTo(new ZoneCheck(true, true, null));
    }

    @Test
    void positionOutsideEveryZonePointsToTheNearestOne() {
        // Testa: que uma posição fora de todas as zonas aponta para a zona mais próxima.
        // Como: base de dados real; cria as zonas West e East e verifica um ponto fora de ambas, mais perto de East.
        // Espera: check devolve ZoneCheck(true, false, east), com a zona East como a mais próxima.
        fixtures.zone(client, "West", 0, 0, 1, 1);
        var east= fixtures.zone(client, "East", 2, 0, 3, 1);

        assertThat(zones.check(client, 0.5, 3.2)).isEqualTo(new ZoneCheck(true, false, east));
    }

    @Test
    void removedZonesAreNotChecked() {
        // Testa: que zonas removidas deixam de contar na verificação de posições.
        // Como: base de dados real; cria a zona Gone, marca-a como removida e verifica um ponto que estava dentro dela.
        // Espera: check devolve ZoneCheck(false, false, null), sem zonas ativas nem zona mais próxima.
        var gone= fixtures.zone(client, "Gone", 0, 0, 1, 1);
        zones.markRemoved(gone, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(zones.check(client, 0.5, 0.5)).isEqualTo(new ZoneCheck(false, false, null));
    }

    @Test
    void demoMunicipalityHasAZoneInVilaPoucaDeAguiar() {
        // Testa: que a zona de demonstração da Câmara cobre Vila Pouca de Aguiar e não cobre Aveiro.
        // Como: base de dados real com os dados de demonstração (V2 e V6); verifica um ponto de Vila Pouca e o de HUB-01.
        // Espera: o ponto de Vila Pouca de Aguiar fica dentro da zona e o ponto de Aveiro fica fora.
        assertThat(zones.check(Fixtures.DEMO_CLIENT, 41.50, -7.64).inside()).isTrue();
        assertThat(zones.check(Fixtures.DEMO_CLIENT, 40.6405, -8.6538).inside()).isFalse();
    }
}
