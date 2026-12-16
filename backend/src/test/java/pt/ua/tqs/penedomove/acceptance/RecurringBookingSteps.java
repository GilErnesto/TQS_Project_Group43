package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.booking.RecurringBookingService;
import pt.ua.tqs.penedomove.booking.WeeklySchedule;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for US8.4: /api/user/recurring-bookings as the logged in user. The scheduler is off in tests, so the check it
 * runs is called by the scenario.
 */
public class RecurringBookingSteps {

    private static final String EVERY_DAY= "[\"MONDAY\",\"TUESDAY\",\"WEDNESDAY\",\"THURSDAY\",\"FRIDAY\",\"SATURDAY\",\"SUNDAY\"]";

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final RecurringBookingService recurring;
    private Instant start;
    private String recurringId;

    public RecurringBookingSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, RecurringBookingService recurring) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.recurring= recurring;
    }

    @Given("I have a recurring booking every day at {string} starting in {int} hours")
    public void iHaveARecurringBooking(String hubAlias, int hours) throws Exception {
        start= ZonedDateTime.now(WeeklySchedule.LISBON).plusHours(hours).truncatedTo(ChronoUnit.MINUTES).toInstant();
        var result= setUp(hubAlias, LocalTime.ofInstant(start, WeeklySchedule.LISBON), true);
        assertThat(result.getStatus()).as("recurring booking").isEqualTo(HttpStatus.CREATED.value());
        recurringId= JsonPath.read(result.getContentAsString(StandardCharsets.UTF_8), "$.id");
    }

    @Given("I pause my recurring booking")
    public void iPauseMyRecurringBooking() throws Exception {
        var status= mvc.perform(post("/api/user/recurring-bookings/%s/pause".formatted(recurringId)).with(csrf())
                        .session(scenario.session()))
                .andReturn().getResponse().getStatus();
        assertThat(status).as("pause").isEqualTo(HttpStatus.OK.value());
    }

    @When("the recurring bookings are checked")
    public void theRecurringBookingsAreChecked() {
        recurring.createDueBookings();
    }

    @When("I set up a recurring booking at {string} without confirming my consent")
    public void iSetUpWithoutConsent(String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/user/recurring-bookings").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\",\"days\":%s,\"time\":\"07:30\",\"consent\":false}"
                                .formatted(scenario.hub(hubAlias).code(), EVERY_DAY)))
                .andReturn());
    }

    @Then("the {vehicleType} at {string} is booked for me at the time I asked for")
    public void theVehicleIsBookedForMe(VehicleType type, String hubAlias) {
        var booking= jdbc.sql("""
                        SELECT v.code, b.start_at, b.recurring_booking_id::text AS recurring
                        FROM booking b JOIN vehicle v ON v.id = b.vehicle_id
                        WHERE b.account_id = ? AND b.status = 'ACTIVE'""")
                .params(UUID.fromString(scenario.accountId()))
                .query((rs, row) -> rs.getString("code") + " " + rs.getTimestamp("start_at").toInstant() + " "
                        + rs.getString("recurring"))
                .single();
        assertThat(booking).isEqualTo(scenario.onlyVehicle(type, hubAlias).code() + " " + start + " " + recurringId);
    }

    @Then("I have no booking")
    public void iHaveNoBooking() {
        assertThat(jdbc.sql("SELECT count(*) FROM booking WHERE account_id = ?")
                .params(UUID.fromString(scenario.accountId())).query(Integer.class).single()).isZero();
    }

    @Then("I am told that a recurring booking was made")
    public void iAmToldItWasMade() {
        assertThat(notifications()).containsExactly("RECURRING_BOOKED");
    }

    @Then("I am told that a recurring booking could not be made")
    public void iAmToldItCouldNotBeMade() {
        assertThat(notifications()).containsExactly("RECURRING_SKIPPED");
    }

    @Then("the recurring booking is not accepted, with the message {string}")
    public void theRecurringBookingIsNotAccepted(String message) throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat((String) JsonPath.read(response.getContentAsString(StandardCharsets.UTF_8), "$.message")).isEqualTo(message);
    }

    private MockHttpServletResponse setUp(String hubAlias, LocalTime time, boolean consent)
            throws Exception {
        return mvc.perform(post("/api/user/recurring-bookings").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\",\"days\":%s,\"time\":\"%s\",\"consent\":%s}"
                                .formatted(scenario.hub(hubAlias).code(), EVERY_DAY, time, consent)))
                .andReturn().getResponse();
    }

    private List<String> notifications() {
        return jdbc.sql("SELECT type FROM notification WHERE account_id = ? ORDER BY created_at")
                .params(UUID.fromString(scenario.accountId())).query(String.class).list();
    }
}
