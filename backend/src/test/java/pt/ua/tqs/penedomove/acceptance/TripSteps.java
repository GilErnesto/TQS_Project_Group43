package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.booking.TripService;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for the trips of US8.2: POST /api/user/trips and POST /api/user/trips/current/end as the logged in user. The
 * time a trip lasted is simulated by moving its start back.
 */
public class TripSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final TripService trips;

    public TripSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, TripService trips) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.trips= trips;
    }

    @Given("I have started my trip at {string}")
    public void iHaveStartedMyTripAt(String hubAlias) throws Exception {
        iStartMyTripAt(hubAlias);
        assertThat(scenario.lastResult().getResponse().getStatus()).as("trip start").isEqualTo(HttpStatus.CREATED.value());
    }

    @When("I start my trip at {string}")
    public void iStartMyTripAt(String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/user/trips").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\"}".formatted(scenario.hub(hubAlias).code())))
                .andReturn());
    }

    @Given("I ended my trip at {string} after {int} minutes")
    public void iEndedMyTripAfter(String hubAlias, int minutes) throws Exception {
        iEndMyTripAfter(hubAlias, minutes);
        assertThat(scenario.lastResult().getResponse().getStatus()).as("trip end").isEqualTo(HttpStatus.OK.value());
    }

    @When("I end my trip at {string} after {int} minutes")
    public void iEndMyTripAfter(String hubAlias, int minutes) throws Exception {
        myTripHasLasted(minutes);
        scenario.lastResult(mvc.perform(post("/api/user/trips/current/end").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\"}".formatted(scenario.hub(hubAlias).code())))
                .andReturn());
    }

    @Given("{string} has no free space")
    public void hasNoFreeSpace(String hubAlias) {
        var hub= scenario.hub(hubAlias);
        var free= jdbc.sql("""
                        SELECT h.capacity - (SELECT count(*) FROM vehicle v WHERE v.hub_id = h.id AND v.state <> 'RETIRED')
                        FROM hub h WHERE h.code = ?""")
                .params(hub.code()).query(Integer.class).single();
        for (var i= 0; i < free; i++) {
            scenario.fixtures().vehicle(hub.clientId(), hub.code(), "E_SCOOTER", "AVAILABLE");
        }
    }

    @When("my trip has lasted {int} minutes")
    public void myTripHasLasted(int minutes) {
        // 5 seconds less, so that the time the request takes does not start another billed minute
        jdbc.sql("""
                UPDATE trip SET started_at = now() - make_interval(mins => ?) + interval '5 seconds'
                WHERE account_id = ? AND status = 'ACTIVE'""")
                .params(minutes, UUID.fromString(scenario.accountId()))
                .update();
        trips.remindTripsNearTheirMaximum();
    }

    @Then("the {vehicleType} from {string} is in use")
    public void theVehicleIsInUse(VehicleType type, String hubAlias) {
        assertThat(vehicleRow(type, hubAlias)).isEqualTo("IN_USE -");
    }

    @Then("the {vehicleType} from {string} is available at {string}")
    public void theVehicleIsAvailableAt(VehicleType type, String hubAlias, String destinationAlias) {
        assertThat(vehicleRow(type, hubAlias)).isEqualTo("AVAILABLE " + scenario.hub(destinationAlias).code());
    }

    @Then("I owe {bigdecimal} € for {int} minutes, {int} of them overtime")
    public void iOweFor(BigDecimal amount, int minutes, int overtime) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        var body= body(result);
        assertThat((Integer) JsonPath.read(body, "$.billedMinutes")).isEqualTo(minutes);
        assertThat((Integer) JsonPath.read(body, "$.overtimeMinutes")).isEqualTo(overtime);
        assertThat(new BigDecimal(JsonPath.read(body, "$.finalAmount").toString())).isEqualByComparingTo(amount);
        var charge= jdbc.sql("SELECT amount FROM charge WHERE account_id = ? AND kind = 'TRIP' AND status = 'PENDING'")
                .params(UUID.fromString(scenario.accountId())).query(BigDecimal.class).single();
        assertThat(charge).isEqualByComparingTo(amount);
    }

    @Then("the trip is refused because the vehicle is at {string}")
    public void theTripIsRefusedBecauseTheVehicleIsAt(String hubAlias) throws Exception {
        theTripIsRefusedWith("The vehicle is not at this hub. It is at %s.".formatted(scenario.hub(hubAlias).code()));
    }

    @Then("the trip is refused with the message {string}")
    public void theTripIsRefusedWith(String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    @Then("I am told that my trip is about to reach its maximum duration")
    public void iAmToldThatMyTripIsAboutToReachItsMaximum() {
        var types= jdbc.sql("SELECT type FROM notification WHERE account_id = ?")
                .params(UUID.fromString(scenario.accountId())).query(String.class).list();
        assertThat(types).containsExactly("TRIP_ENDING");
    }

    private String vehicleRow(VehicleType type, String hubAlias) {
        return jdbc.sql("""
                        SELECT v.state || ' ' || coalesce(h.code, '-') FROM vehicle v LEFT JOIN hub h ON h.id = v.hub_id
                        WHERE v.code = ?""")
                .params(scenario.onlyVehicle(type, hubAlias).code()).query(String.class).single();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
