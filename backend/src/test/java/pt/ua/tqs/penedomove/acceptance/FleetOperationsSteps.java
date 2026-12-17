package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public class FleetOperationsSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final AccountSteps accountSteps;

    public FleetOperationsSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, AccountSteps accountSteps) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.accountSteps= accountSteps;
    }

    @Given("a hub {string} with capacity {int} at {double}, {double}")
    public void aHubWithCapacity(String alias, int capacity, double lat, double lon) {
        var clientId= scenario.client();
        var code= scenario.fixtures().hub(clientId, capacity, lat, lon);
        scenario.addHub(new ScenarioContext.Hub(alias, code, clientId, lat, lon));
    }

    @Given("the {vehicleType} at {string} sent its last reading {int} minutes ago")
    public void theVehicleSentItsLastReading(VehicleType type, String hubAlias, int minutes) {
        scenario.fixtures().lastReading(scenario.onlyVehicle(type, hubAlias).code(),
                Instant.now().minus(Duration.ofMinutes(minutes)));
    }

    @Given("the {vehicleType} at {string} has an ended trip in its history")
    public void theVehicleHasAnEndedTrip(VehicleType type, String hubAlias) {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var start= Instant.now().minus(Duration.ofDays(2));
        scenario.fixtures().trip(vehicle.code(), vehicle.hub().code(), vehicle.hub().code(), start,
                start.plus(Duration.ofMinutes(25)));
    }

    @When("I open the fleet list")
    public void iOpenTheFleetList() throws Exception {
        scenario.lastResult(mvc.perform(get("/api/admin/vehicles").session(scenario.session())).andReturn());
    }

    @When("I open the fleet list filtered by {word} {string}")
    public void iOpenTheFleetListFiltered(String filter, String value) throws Exception {
        var parameter= switch (filter) {
            case "state" -> new String[] {"state", value.toUpperCase(Locale.ROOT).replace('-', '_')};
            case "type" -> new String[] {"type", value.toUpperCase(Locale.ROOT).replace('-', '_')};
            case "hub" -> new String[] {"hubCode", scenario.hub(value).code()};
            default -> new String[] {"clientId", scenario.hub(value).clientId()};
        };
        scenario.lastResult(mvc.perform(get("/api/admin/vehicles").param(parameter[0], parameter[1])
                        .session(scenario.session()))
                .andReturn());
    }

    @When("I move the {vehicleType} at {string} to {string}")
    public void iMoveTheVehicle(VehicleType type, String hubAlias, String target) throws Exception {
        move(type, hubAlias, scenario.hub(target).code());
    }

    @When("I move the {vehicleType} at {string} to a hub that does not exist")
    public void iMoveTheVehicleToAnUnknownHub(VehicleType type, String hubAlias) throws Exception {
        move(type, hubAlias, "NOWHERE-" + UUID.randomUUID().toString().substring(0, 6));
    }

    @When("I retire the {vehicleType} at {string}")
    public void iRetireTheVehicle(VehicleType type, String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/admin/vehicles/%s/retire".formatted(code(type, hubAlias)))
                        .with(csrf()).session(scenario.session()))
                .andReturn());
    }

    @When("I change the state of the {vehicleType} at {string} to {word}")
    public void iChangeTheState(VehicleType type, String hubAlias, String state) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/admin/vehicles/%s/state".formatted(code(type, hubAlias)))
                        .with(csrf()).session(scenario.session()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"%s\"}".formatted(state.toUpperCase(Locale.ROOT))))
                .andReturn());
    }

    @When("I try to change the state of the {vehicleType} at {string} to {word}")
    public void iTryToChangeTheState(VehicleType type, String hubAlias, String state) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/client/vehicles/%s".formatted(code(type, hubAlias)))
                        .with(csrf()).session(scenario.session()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"%s\"}".formatted(state.toUpperCase(Locale.ROOT))))
                .andReturn());
    }

    @Then("the fleet list shows the {vehicleType} at {string} as {word} with {int}% battery, at its hub, with its client and its last reading")
    public void theFleetListShows(VehicleType type, String hubAlias, String state, int battery) throws Exception {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var row= row(vehicle.code());
        assertThat(row).containsEntry("state", state.toUpperCase(Locale.ROOT))
                .containsEntry("hubCode", vehicle.hub().code())
                .containsEntry("clientId", vehicle.hub().clientId());
        assertThat(((Number) row.get("batteryPercent")).intValue()).isEqualTo(battery);
        assertThat(row.get("clientName")).isNotNull();
        assertThat(row.get("lastReadingAt")).isNotNull();
    }

    @Then("the fleet list includes the {vehicleType} at {string} but not the {vehicleType} at {string}")
    public void theFleetListIncludes(VehicleType shown, String shownHub, VehicleType hidden, String hiddenHub)
            throws Exception {
        List<String> codes= JsonPath.read(body(ok()), "$[*].code");
        assertThat(codes).contains(scenario.onlyVehicle(shown, shownHub).code())
                .doesNotContain(scenario.onlyVehicle(hidden, hiddenHub).code());
    }

    @Then("the {vehicleType} at {string} is highlighted as without telemetry")
    public void theVehicleIsHighlighted(VehicleType type, String hubAlias) throws Exception {
        assertThat(row(scenario.onlyVehicle(type, hubAlias).code())).containsEntry("telemetryOverdue", true);
    }

    @Then("the {vehicleType} at {string} is not highlighted as without telemetry")
    public void theVehicleIsNotHighlighted(VehicleType type, String hubAlias) throws Exception {
        assertThat(row(scenario.onlyVehicle(type, hubAlias).code())).containsEntry("telemetryOverdue", false);
    }

    @Then("the {vehicleType} that was at {string} is now at the hub {string}")
    public void theVehicleIsNowAt(VehicleType type, String formerHub, String target) throws Exception {
        var result= mvc.perform(get("/api/admin/vehicles/" + code(type, formerHub)).session(scenario.session()))
                .andReturn();
        assertThat((String) JsonPath.read(body(result), "$.hubCode")).isEqualTo(scenario.hub(target).code());
    }

    @Then("the open ticket of the {vehicleType} at {string} is closed")
    public void theOpenTicketIsClosed(VehicleType type, String hubAlias) {
        assertThat(jdbc.sql("""
                        SELECT t.status FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?""")
                .params(code(type, hubAlias)).query(String.class).single()).isEqualTo("CLOSED");
    }

    @Then("the trip of the {vehicleType} at {string} is still recorded")
    public void theTripIsStillRecorded(VehicleType type, String hubAlias) {
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM trip t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?""")
                .params(code(type, hubAlias)).query(Long.class).single()).isEqualTo(1L);
    }

    @Then("the history of the {vehicleType} at {string} shows a manual change from {word} to {word} by me")
    public void theHistoryShows(VehicleType type, String hubAlias, String from, String to) throws Exception {
        var result= mvc.perform(get("/api/admin/vehicles/%s/history".formatted(code(type, hubAlias)))
                .session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(HttpStatus.OK.value());
        List<Map<String, Object>> entries= JsonPath.read(body(result),
                "$[?(@.cause == 'MANUAL' && @.from == '%s' && @.to == '%s')]".formatted(from, to));
        assertThat(entries).hasSize(1);
        assertThat(entries.getFirst()).containsEntry("changedBy", accountSteps.myEmail());
    }

    @Then("the change is accepted")
    public void theChangeIsAccepted() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Then("the change is refused")
    public void theChangeIsRefused() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isBetween(400, 499);
    }

    @Then("the list shows the {vehicleType} at {string} as {word} with {int}% battery at its hub")
    public void theListShowsTheVehicle(VehicleType type, String hubAlias, String state, int battery)
            throws Exception {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        List<Map<String, Object>> rows= JsonPath.read(body(ok()), "$[?(@.id == '%s')]".formatted(vehicle.code()));
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst()).containsEntry("state", state.toUpperCase(Locale.ROOT))
                .containsEntry("hubCode", vehicle.hub().code());
        assertThat(((Number) rows.getFirst().get("batteryPercent")).intValue()).isEqualTo(battery);
    }

    @Then("the list shows the hub {string} with capacity {int} and {int} vehicle(s)")
    public void theListShowsTheHub(String hubAlias, int capacity, int vehicles) throws Exception {
        List<Map<String, Object>> rows= JsonPath.read(body(ok()),
                "$[?(@.code == '%s')]".formatted(scenario.hub(hubAlias).code()));
        assertThat(rows).hasSize(1);
        assertThat(((Number) rows.getFirst().get("capacity")).intValue()).isEqualTo(capacity);
        assertThat(((Number) rows.getFirst().get("vehicles")).intValue()).isEqualTo(vehicles);
    }

    private void move(VehicleType type, String hubAlias, String hubCode) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/admin/vehicles/%s/move".formatted(code(type, hubAlias)))
                        .with(csrf()).session(scenario.session()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\"}".formatted(hubCode)))
                .andReturn());
    }

    private String code(VehicleType type, String hubAlias) {
        return scenario.onlyVehicle(type, hubAlias).code();
    }

    private Map<String, Object> row(String code) throws Exception {
        var result= mvc.perform(get("/api/admin/vehicles").session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        List<Map<String, Object>> rows= JsonPath.read(body(result), "$[?(@.code == '%s')]".formatted(code));
        assertThat(rows).as("fleet rows of %s", code).hasSize(1);
        return rows.getFirst();
    }

    private MvcResult ok() {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        return result;
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
