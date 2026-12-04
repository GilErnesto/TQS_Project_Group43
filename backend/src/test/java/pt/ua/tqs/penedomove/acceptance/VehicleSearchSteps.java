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
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for GET /api/user/vehicles/search and for GET /api/user/vehicles/suggestions, which repeats the parameters
 * of the last search. Assertions only look at the hubs created in the scenario, so the demo fleet and data left by
 * other tests never change the outcome.
 */
public class VehicleSearchSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private Double lat;
    private Double lon;
    private String searchedHubAlias;
    private VehicleType searchedType;

    public VehicleSearchSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("my location is {double}, {double}")
    public void myLocationIs(double lat, double lon) {
        this.lat= lat;
        this.lon= lon;
    }

    @Given("only my latitude {double} is known")
    public void onlyMyLatitudeIsKnown(double lat) {
        this.lat= lat;
        this.lon= null;
    }

    @When("I search for available vehicles")
    public void iSearchForAvailableVehicles() throws Exception {
        search(null, null);
    }

    @When("I search for available vehicles at {string}")
    public void iSearchForAvailableVehiclesAt(String hubAlias) throws Exception {
        search(hubAlias, null);
    }

    @When("I search for available {vehicleType}s")
    public void iSearchForAvailableVehiclesOfType(VehicleType type) throws Exception {
        search(null, type);
    }

    @When("I search for available {vehicleType}s at {string}")
    public void iSearchForAvailableVehiclesOfTypeAt(VehicleType type, String hubAlias) throws Exception {
        search(hubAlias, type);
    }

    @When("I ask for suggestions of other hubs")
    public void iAskForSuggestionsOfOtherHubs() throws Exception {
        request("/api/user/vehicles/suggestions", searchedHubAlias, searchedType);
    }

    @Then("no vehicles are found")
    public void noVehiclesAreFound() throws Exception {
        assertThat(results()).isEmpty();
    }

    @Then("the results show exactly:")
    public void theResultsShowExactly(DataTable expected) throws Exception {
        var shown= hubsOfThisScenario().stream()
                .flatMap(hub -> vehiclesOf(hub).stream().map(vehicle -> List.of(
                        aliasOf(hub),
                        ParameterTypes.readable(VehicleType.valueOf((String) vehicle.get("type"))),
                        String.valueOf(vehicle.get("batteryPercent")))))
                .toList();

        assertThat(shown).containsExactlyInAnyOrderElementsOf(expected.cells().subList(1, expected.height()));
    }

    @Then("the hubs are listed nearest first:")
    public void theHubsAreListedNearestFirst(DataTable expected) throws Exception {
        var everyDistance= results().stream().map(VehicleSearchSteps::distanceOf).toList();
        assertThat(everyDistance).doesNotContainNull().isSorted();

        var listed= hubsOfThisScenario().stream()
                .map(hub -> List.of(aliasOf(hub), String.valueOf(Math.round(distanceOf(hub) / 1000.0))))
                .toList();
        assertThat(listed).containsExactlyElementsOf(expected.cells().subList(1, expected.height()));
    }

    @Then("the results include the hubs {string} and {string}")
    public void theResultsIncludeTheHubs(String firstAlias, String secondAlias) throws Exception {
        assertThat(hubsOfThisScenario()).extracting(this::aliasOf).contains(firstAlias, secondAlias);
    }

    @Then("no hub shows a distance")
    public void noHubShowsADistance() throws Exception {
        assertThat(results()).isNotEmpty().allSatisfy(hub -> assertThat(hub.get("distanceMetres")).isNull());
    }

    @Then("the search is rejected with the message {string}")
    public void theSearchIsRejectedWithTheMessage(String message) throws Exception {
        var response= scenario.lastResult().getResponse();

        assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat((String) JsonPath.read(body(), "$.message")).isEqualTo(message);
    }

    private void search(String hubAlias, VehicleType type) throws Exception {
        searchedHubAlias= hubAlias;
        searchedType= type;
        request("/api/user/vehicles/search", hubAlias, type);
    }

    private void request(String url, String hubAlias, VehicleType type) throws Exception {
        var request= get(url).session(scenario.session());
        if (hubAlias != null) {
            request.param("hubCode", scenario.hub(hubAlias).code());
        }
        if (type != null) {
            request.param("type", type.name());
        }
        if (lat != null) {
            request.param("lat", String.valueOf(lat));
        }
        if (lon != null) {
            request.param("lon", String.valueOf(lon));
        }
        scenario.lastResult(mvc.perform(request).andReturn());
    }

    private List<Map<String, Object>> results() throws Exception {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        return JsonPath.read(body(), "$");
    }

    private List<Map<String, Object>> hubsOfThisScenario() throws Exception {
        return results().stream()
                .filter(hub -> scenario.hubWithCode((String) hub.get("hubCode")).isPresent())
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> vehiclesOf(Map<String, Object> hub) {
        return (List<Map<String, Object>>) hub.get("vehicles");
    }

    private String aliasOf(Map<String, Object> hub) {
        return scenario.hubWithCode((String) hub.get("hubCode")).orElseThrow().alias();
    }

    private static Long distanceOf(Map<String, Object> hub) {
        var distance= (Number) hub.get("distanceMetres");
        return distance == null ? null : distance.longValue();
    }

    private String body() throws Exception {
        return scenario.lastResult().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
