package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** Steps for US5.2: GET /api/user/routes/fastest. The paths around the hubs come from {@link ScenicRouteSteps}. */
public class FastestRouteSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public FastestRouteSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @When("I ask for the fastest routes for the {vehicleType} at {string} to {double}, {double}")
    public void iAskForTheFastestRoutes(VehicleType type, String hubAlias, double lat, double lon) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/user/routes/fastest")
                        .param("vehicleCode", scenario.onlyVehicle(type, hubAlias).code())
                        .param("lat", String.valueOf(lat))
                        .param("lon", String.valueOf(lon))
                        .session(scenario.session()))
                .andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Then("I am offered exactly these routes, in this order:")
    public void iAmOfferedTheseRoutes(DataTable expected) throws Exception {
        var shown= routes().stream()
                .map(route -> List.of(
                        scenario.hubWithCode((String) route.get("endHubCode")).orElseThrow().alias(),
                        String.valueOf(route.get("distanceMetres")),
                        String.valueOf(route.get("estimatedMinutes"))))
                .toList();

        assertThat(shown).containsExactlyElementsOf(expected.cells().subList(1, expected.height()));
    }

    @Then("{int} fastest routes are suggested")
    public void fastestRoutesAreSuggested(int count) throws Exception {
        assertThat(routes()).hasSize(count);
    }

    private List<Map<String, Object>> routes() throws Exception {
        return JsonPath.read(scenario.lastResult().getResponse().getContentAsString(StandardCharsets.UTF_8), "$");
    }
}
