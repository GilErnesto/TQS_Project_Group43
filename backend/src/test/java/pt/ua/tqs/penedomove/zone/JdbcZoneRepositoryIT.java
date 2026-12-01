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
        assertThat(zones.validArea(area)).isFalse();
    }

    @Test
    void addedZoneIsStoredAsAMultiPolygonOfItsClient() {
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
        fixtures.zone(client, "West", 0, 0, 1, 1);
        fixtures.zone(client, "East", 2, 0, 3, 1);

        assertThat(zones.check(client, 0.5, 2.5)).isEqualTo(new ZoneCheck(true, true, null));
    }

    @Test
    void positionOutsideEveryZonePointsToTheNearestOne() {
        fixtures.zone(client, "West", 0, 0, 1, 1);
        var east= fixtures.zone(client, "East", 2, 0, 3, 1);

        assertThat(zones.check(client, 0.5, 3.2)).isEqualTo(new ZoneCheck(true, false, east));
    }

    @Test
    void removedZonesAreNotChecked() {
        var gone= fixtures.zone(client, "Gone", 0, 0, 1, 1);
        zones.markRemoved(gone, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(zones.check(client, 0.5, 0.5)).isEqualTo(new ZoneCheck(false, false, null));
    }

    @Test
    void demoMunicipalityHasAZoneInVilaPoucaDeAguiar() {
        assertThat(zones.check(Fixtures.DEMO_CLIENT, 41.50, -7.64).inside()).isTrue();
        assertThat(zones.check(Fixtures.DEMO_CLIENT, 40.6405, -8.6538).inside()).isFalse();
    }
}
