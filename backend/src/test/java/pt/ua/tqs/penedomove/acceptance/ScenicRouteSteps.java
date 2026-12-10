package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** Steps for US5.1: the paths and points of interest around the hubs, and GET /api/user/routes/scenic. */
public class ScenicRouteSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public ScenicRouteSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("an approved path from {string} to {string}")
    public void anApprovedPath(String from, String to) {
        pathBetween(from, to, true, 0);
    }

    @Given("an approved path from {string} to {string} that climbs {int}%")
    public void anApprovedPathThatClimbs(String from, String to, int slopePct) {
        pathBetween(from, to, true, slopePct);
    }

    @Given("a path that is not approved from {string} to {string}")
    public void aPathThatIsNotApproved(String from, String to) {
        pathBetween(from, to, false, 0);
    }

    @Given("an approved path from {string} to {string} through {double}, {double}")
    public void anApprovedPathThrough(String from, String to, double lat, double lon) {
        var start= scenario.hub(from);
        var end= scenario.hub(to);
        scenario.fixtures().path(true, 0, start.lat(), start.lon(), lat, lon, end.lat(), end.lon());
    }

    @Given("an approved path from {string} to nowhere at {double}, {double}")
    public void anApprovedPathToNowhere(String from, double lat, double lon) {
        var start= scenario.hub(from);
        scenario.fixtures().path(true, 0, start.lat(), start.lon(), lat, lon);
    }

    @Given("a viewpoint {string} at {double}, {double}")
    public void aViewpoint(String name, double lat, double lon) {
        scenario.fixtures().pointOfInterest(name, "VIEWPOINT", lat, lon);
    }

    @Given("a point of interest {string} at {double}, {double}")
    public void aPointOfInterest(String name, double lat, double lon) {
        scenario.fixtures().pointOfInterest(name, "POI", lat, lon);
    }

    @Given("the client of {string} allows trips of at most {int} minutes")
    public void theClientAllowsTripsOfAtMost(String hubAlias, int minutes) {
        scenario.fixtures().maximumDuration(scenario.hub(hubAlias).clientId(), minutes);
    }

    @When("I ask for scenic routes for the {vehicleType} at {string}")
    public void iAskForScenicRoutes(VehicleType type, String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/user/routes/scenic")
                        .param("vehicleCode", scenario.onlyVehicle(type, hubAlias).code())
                        .session(scenario.session()))
                .andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Then("I am suggested exactly these routes, in this order:")
    public void iAmSuggestedTheseRoutes(DataTable expected) throws Exception {
        var shown= routes().stream()
                .map(route -> List.of(
                        scenario.hubWithCode((String) route.get("endHubCode")).orElseThrow().alias(),
                        pointsOf(route),
                        String.valueOf(route.get("estimatedMinutes"))))
                .toList();

        assertThat(shown).containsExactlyElementsOf(expected.cells().subList(1, expected.height()));
    }

    @Then("{int} scenic routes are suggested")
    public void scenicRoutesAreSuggested(int count) throws Exception {
        assertThat(routes()).hasSize(count);
    }

    @Then("no scenic route is suggested")
    public void noScenicRouteIsSuggested() throws Exception {
        assertThat(routes()).isEmpty();
    }

    private void pathBetween(String from, String to, boolean approved, double slopePct) {
        var start= scenario.hub(from);
        var end= scenario.hub(to);
        scenario.fixtures().path(approved, slopePct, start.lat(), start.lon(), end.lat(), end.lon());
    }

    private List<Map<String, Object>> routes() throws Exception {
        return JsonPath.read(scenario.lastResult().getResponse().getContentAsString(StandardCharsets.UTF_8), "$");
    }

    @SuppressWarnings("unchecked")
    private static String pointsOf(Map<String, Object> route) {
        return ((List<Map<String, Object>>) route.get("pointsOfInterest")).stream()
                .map(point -> (String) point.get("name"))
                .collect(Collectors.joining(", "));
    }
}
