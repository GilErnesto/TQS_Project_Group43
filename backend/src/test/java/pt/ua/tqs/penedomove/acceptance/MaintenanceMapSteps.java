package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** Steps for US3.3, as the logged in technician: GET /api/technician/vehicles/map. Vehicles are named by type and hub. */
public class MaintenanceMapSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public MaintenanceMapSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("the {vehicleType} at {string} last reported its position at {double}, {double}")
    public void lastReportedItsPositionAt(VehicleType type, String hubAlias, double lat, double lon) {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        scenario.fixtures().position(code, lat, lon);
        scenario.fixtures().lastReading(code, Instant.now());
    }

    @Given("the {vehicleType} at {string} reported the fault {string}")
    public void reportedTheFault(VehicleType type, String hubAlias, String faultCode) {
        scenario.fixtures().faultAlert(scenario.onlyVehicle(type, hubAlias).code(), faultCode, Instant.now());
    }

    @When("I open the maintenance map")
    public void iOpenTheMaintenanceMap() throws Exception {
        var result= mvc.perform(get("/api/technician/vehicles/map").session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).as("opening the maintenance map").isEqualTo(HttpStatus.OK.value());
        scenario.lastResult(result);
    }

    @Then("the map shows the {vehicleType} at {string} at {double}, {double}")
    public void theMapShowsTheVehicleAt(VehicleType type, String hubAlias, double lat, double lon) throws Exception {
        var vehicle= onTheMap(type, hubAlias);
        assertThat(((Number) vehicle.get("lat")).doubleValue()).isCloseTo(lat, offset(1e-9));
        assertThat(((Number) vehicle.get("lon")).doubleValue()).isCloseTo(lon, offset(1e-9));
        assertThat(vehicle).containsEntry("hubCode", scenario.onlyVehicle(type, hubAlias).hub().code());
    }

    @Then("the map shows the {vehicleType} at {string} at {double}, {double} with the fault {string}")
    public void theMapShowsTheVehicleWithTheFault(VehicleType type, String hubAlias, double lat, double lon, String fault)
            throws Exception {
        theMapShowsTheVehicleAt(type, hubAlias, lat, lon);
        var vehicle= onTheMap(type, hubAlias);
        assertThat(vehicle).containsEntry("faultCode", fault);
        assertThat(vehicle.get("lastReadingAt")).isNotNull();
    }

    @Then("the {vehicleType} at {string} has no ticket on the map yet")
    public void hasNoTicketOnTheMapYet(VehicleType type, String hubAlias) throws Exception {
        assertThat(onTheMap(type, hubAlias).get("ticket")).isNull();
    }

    @Then("the {vehicleType} at {string} on the map shows its open ticket with the fault {string} and about {int} minutes left")
    public void showsItsOpenTicket(VehicleType type, String hubAlias, String fault, int minutes) throws Exception {
        var vehicle= onTheMap(type, hubAlias);
        assertThat(vehicle).containsEntry("faultCode", fault);
        @SuppressWarnings("unchecked")
        var ticket= (Map<String, Object>) vehicle.get("ticket");
        assertThat(ticket).as("the open ticket").isNotNull();
        assertThat(ticket).containsEntry("status", "OPEN");
        assertThat(ticket.get("slaDeadline")).isNotNull();
        assertThat(((Number) ticket.get("timeLeft")).longValue()).isBetween(minutes - 2L, (long) minutes);
    }

    @Then("the {vehicleType} at {string} is not on the map")
    public void isNotOnTheMap(VehicleType type, String hubAlias) throws Exception {
        assertThat(listed(type, hubAlias)).isEmpty();
    }

    private Map<String, Object> onTheMap(VehicleType type, String hubAlias) throws Exception {
        var matching= listed(type, hubAlias);
        assertThat(matching).as("the %s at %s on the map", type, hubAlias).hasSize(1);
        return matching.getFirst();
    }

    private List<Map<String, Object>> listed(VehicleType type, String hubAlias) throws Exception {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        List<Map<String, Object>> all= JsonPath.read(
                scenario.lastResult().getResponse().getContentAsString(StandardCharsets.UTF_8), "$");
        return all.stream().filter(vehicle -> code.equals(vehicle.get("code"))).toList();
    }
}
