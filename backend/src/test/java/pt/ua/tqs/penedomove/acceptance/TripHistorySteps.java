package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** Steps for US8.5: the user's past trips of a month, through GET /api/user/trips?month=. */
public class TripHistorySteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public TripHistorySteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("I rode the {vehicleType} from {string} to {string} on {string} for {int} minutes and paid {bigdecimal} €")
    public void iRode(VehicleType type, String fromAlias, String toAlias, String startedAt, int minutes,
            BigDecimal paid) {
        var vehicle= scenario.onlyVehicle(type, "Ribeira");
        var from= Instant.parse(startedAt);
        scenario.fixtures().endedTrip(vehicle.code(), scenario.hub(fromAlias).code(), scenario.hub(toAlias).code(),
                scenario.accountId(), from, from.plusSeconds(minutes * 60L), minutes, BigDecimal.ZERO, paid);
    }

    @When("I look at my trips of {string}")
    public void iLookAtMyTripsOf(String month) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/user/trips").param("month", month).session(scenario.session()))
                .andReturn());
    }

    @Then("I see {int} trips costing {bigdecimal} € in total")
    public void iSeeTripsCosting(int trips, BigDecimal total) throws Exception {
        assertThat(status()).isEqualTo(HttpStatus.OK.value());
        assertThat(JsonPath.<Integer>read(body(), "$.totalTrips")).isEqualTo(trips);
        assertThat(JsonPath.<List<?>>read(body(), "$.trips")).hasSize(trips);
        assertThat(new BigDecimal(JsonPath.read(body(), "$.totalCharged").toString())).isEqualByComparingTo(total);
    }

    @Then("the first trip went from {string} to {string} in {int} minutes for {bigdecimal} €")
    public void theFirstTripWent(String fromAlias, String toAlias, int minutes, BigDecimal paid) throws Exception {
        assertThat(JsonPath.<String>read(body(), "$.trips[0].startHubCode")).isEqualTo(scenario.hub(fromAlias).code());
        assertThat(JsonPath.<String>read(body(), "$.trips[0].endHubCode")).isEqualTo(scenario.hub(toAlias).code());
        assertThat(JsonPath.<Integer>read(body(), "$.trips[0].billedMinutes")).isEqualTo(minutes);
        assertThat(new BigDecimal(JsonPath.read(body(), "$.trips[0].finalAmount").toString()))
                .isEqualByComparingTo(paid);
    }

    @Then("my trips are refused as a bad request")
    public void myTripsAreRefused() {
        assertThat(status()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    private int status() {
        return scenario.lastResult().getResponse().getStatus();
    }

    private String body() throws Exception {
        return scenario.lastResult().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
