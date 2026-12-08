package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/** Steps for the trip history of US8.5: GET /api/user/trips?month= as the logged in user. Dates are in Lisbon time. */
public class TripHistorySteps {

    private static final ZoneId LISBON= ZoneId.of("Europe/Lisbon");

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public TripHistorySteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("I rode the {vehicleType} from {string} to {string} on {word} at {word} for {int} minutes, paying {bigdecimal} €")
    public void iRode(VehicleType type, String fromAlias, String toAlias, String date, String time, int minutes,
            BigDecimal amount) {
        var startedAt= LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(LISBON).toInstant();
        scenario.fixtures().endedTrip(scenario.accountId(), scenario.onlyVehicle(type, fromAlias).code(),
                scenario.hub(fromAlias).code(), scenario.hub(toAlias).code(), startedAt, minutes, amount.toPlainString());
    }

    @Given("I was charged a no-show fee of {bigdecimal} € at {string} on {word}")
    public void iWasChargedANoShowFee(BigDecimal amount, String hubAlias, String date) {
        var hub= scenario.hub(hubAlias);
        var vehicle= scenario.fixtures().vehicle(hub.clientId(), hub.code(), "E_SCOOTER", "AVAILABLE");
        var chargedAt= LocalDate.parse(date).atTime(8, 20).atZone(LISBON).toInstant();
        scenario.fixtures().noShowFee(scenario.accountId(), vehicle, hub.code(), chargedAt, amount.toPlainString(), "PAID");
    }

    @When("I look at my trips of {word}")
    public void iLookAtMyTripsOf(String month) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/user/trips").param("month", month).session(scenario.session()))
                .andReturn());
    }

    @Then("I see {int} trip(s), the newest first, costing {bigdecimal} €")
    public void iSeeTrips(int count, BigDecimal total) throws Exception {
        var body= okBody();
        List<String> starts= JsonPath.read(body, "$.trips[*].startedAt");
        assertThat(starts).hasSize(count);
        assertThat(starts).isSortedAccordingTo((a, b) -> b.compareTo(a));
        assertThat((Integer) JsonPath.read(body, "$.tripCount")).isEqualTo(count);
        assertThat(amount(body, "$.tripsTotal")).isEqualByComparingTo(total);
    }

    @Then("I see {int} no-show fee(s) costing {bigdecimal} €")
    public void iSeeNoShowFees(int count, BigDecimal total) throws Exception {
        var body= okBody();
        assertThat((List<?>) JsonPath.read(body, "$.noShowFees")).hasSize(count);
        assertThat(amount(body, "$.noShowFeesTotal")).isEqualByComparingTo(total);
    }

    @Then("I was charged {bigdecimal} € in total")
    public void iWasChargedInTotal(BigDecimal total) throws Exception {
        assertThat(amount(okBody(), "$.totalCharged")).isEqualByComparingTo(total);
    }

    @Then("the history is refused with the message {string}")
    public void theHistoryIsRefusedWith(String message) throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat((String) JsonPath.read(response.getContentAsString(StandardCharsets.UTF_8), "$.message"))
                .isEqualTo(message);
    }

    private String okBody() throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static BigDecimal amount(String body, String path) {
        return new BigDecimal(JsonPath.read(body, path).toString());
    }
}
