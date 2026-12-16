package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Steps for US3.2: the zones a user sees on the map, through GET /api/user/zones. Zones are named by alias and made
 * as rectangles.
 */
public class ZoneMapSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final Map<String, String> zones= new HashMap<>();

    public ZoneMapSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
    }

    @Given("the client of {string} has a zone {string} from {double}, {double} to {double}, {double}")
    public void theClientHasAZone(String hubAlias, String name, double minLon, double minLat, double maxLon,
            double maxLat) {
        var id= scenario.fixtures().zone(scenario.hub(hubAlias).clientId(), name, minLon, minLat, maxLon, maxLat);
        zones.put(name, id);
    }

    @Given("the zone {string} was removed")
    public void theZoneWasRemoved(String name) {
        jdbc.sql("UPDATE restricted_zone SET removed_at = now() WHERE id = ?")
                .params(UUID.fromString(zones.get(name)))
                .update();
    }

    @When("I look at the zones of the client of {string}")
    public void iLookAtTheZones(String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/user/zones")
                        .param("clientId", scenario.hub(hubAlias).clientId())
                        .session(scenario.session()))
                .andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Then("I see the zone {string} with a polygon from {double}, {double} to {double}, {double}")
    public void iSeeTheZoneWithAPolygon(String name, double minLon, double minLat, double maxLon, double maxLat)
            throws Exception {
        var rings= JsonPath.<List<List<List<Double>>>>read(body(),
                "$[?(@.name == '%s')].area.coordinates[0][0]".formatted(name));
        assertThat(rings).as("the zone %s in the answer", name).hasSize(1);
        var corners= rings.getFirst();
        assertThat(corners).extracting(point -> point.get(0)).containsOnly(minLon, maxLon);
        assertThat(corners).extracting(point -> point.get(1)).containsOnly(minLat, maxLat);
        assertThat(JsonPath.<List<String>>read(body(), "$[?(@.name == '%s')].area.type".formatted(name)))
                .containsExactly("MultiPolygon");
    }

    @Then("I see only the zone {string}")
    public void iSeeOnlyTheZone(String name) throws Exception {
        assertThat(JsonPath.<List<String>>read(body(), "$[*].name")).containsExactly(name);
    }

    private String body() throws Exception {
        return scenario.lastResult().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
