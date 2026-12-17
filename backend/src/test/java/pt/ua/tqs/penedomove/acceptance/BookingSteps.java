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
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.booking.BookingService;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for the bookings of US8.1: POST /api/user/bookings as the logged in user. Time passing is simulated by moving
 * the booking back in time and running the same check the scheduler runs.
 */
public class BookingSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final BookingService bookings;

    public BookingSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, BookingService bookings) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.bookings= bookings;
    }

    @Given("I have a payment method")
    public void iHaveAPaymentMethod() {
        scenario.fixtures().paymentMethod(scenario.accountId());
    }

    @Given("someone else has booked the {vehicleType} at {string}")
    public void someoneElseHasBooked(VehicleType type, String hubAlias) {
        var other= scenario.fixtures().user();
        scenario.fixtures().paymentMethod(other);
        bookings.book(Fixtures.emailOf(other), scenario.onlyVehicle(type, hubAlias).code(), null);
    }

    @Given("I have booked the {vehicleType} at {string}")
    public void iHaveBooked(VehicleType type, String hubAlias) throws Exception {
        iBook(type, hubAlias);
        assertThat(scenario.lastResult().getResponse().getStatus()).as("booking").isEqualTo(HttpStatus.CREATED.value());
    }

    @When("I book the {vehicleType} at {string}")
    public void iBook(VehicleType type, String hubAlias) throws Exception {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        scenario.lastResult(mvc.perform(post("/api/user/bookings").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\"}".formatted(vehicle.code())))
                .andReturn());
    }

    @Given("the hold of my booking ended {int} minute(s) ago")
    public void theHoldOfMyBookingEnded(int minutes) {
        jdbc.sql("""
                UPDATE booking SET start_at = now() - make_interval(mins => ? + 20), hold_until = now() - make_interval(mins => ?)
                WHERE account_id = ? AND status = 'ACTIVE'""")
                .params(minutes, minutes, UUID.fromString(scenario.accountId()))
                .update();
    }

    @When("{int} minutes pass without my trip starting")
    public void minutesPass(int minutes) {
        jdbc.sql("""
                UPDATE booking SET start_at = start_at - make_interval(mins => ?), hold_until = hold_until - make_interval(mins => ?)
                WHERE account_id = ? AND status = 'ACTIVE'""")
                .params(minutes, minutes, UUID.fromString(scenario.accountId()))
                .update();
        bookings.expireEndedHolds();
    }

    @Then("my booking is confirmed and held for {int} minutes")
    public void myBookingIsConfirmedAndHeldFor(int minutes) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
        var body= body(result);
        assertThat((String) JsonPath.read(body, "$.status")).isEqualTo("ACTIVE");
        var startAt= Instant.parse(JsonPath.read(body, "$.startAt"));
        assertThat(Instant.parse((String) JsonPath.read(body, "$.holdUntil"))).isEqualTo(startAt.plus(Duration.ofMinutes(minutes)));
    }

    @Then("the booking is refused with the message {string}")
    public void theBookingIsRefusedWith(String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    @Then("the {vehicleType} at {string} is reserved")
    public void theVehicleIsReserved(VehicleType type, String hubAlias) {
        assertThat(state(type, hubAlias)).isEqualTo("RESERVED");
    }

    @Then("the {vehicleType} at {string} is still available")
    public void theVehicleIsStillAvailable(VehicleType type, String hubAlias) {
        assertThat(state(type, hubAlias)).isEqualTo("AVAILABLE");
    }

    @Then("my booking has expired")
    public void myBookingHasExpired() {
        assertThat(myLastBookingStatus()).isEqualTo("EXPIRED");
    }

    @Then("my booking has been cancelled")
    public void myBookingHasBeenCancelled() {
        assertThat(myLastBookingStatus()).isEqualTo("CANCELLED");
    }

    @Then("I owe a no-show fee of {bigdecimal} €")
    public void iOweANoShowFeeOf(BigDecimal fee) {
        var charges= jdbc.sql("SELECT amount FROM charge WHERE account_id = ? AND kind = 'NO_SHOW' AND status = 'PENDING'")
                .params(UUID.fromString(scenario.accountId())).query(BigDecimal.class).list();
        assertThat(charges).singleElement().satisfies(amount -> assertThat(amount).isEqualByComparingTo(fee));
    }

    @Then("I owe nothing")
    public void iOweNothing() {
        assertThat(jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?")
                .params(UUID.fromString(scenario.accountId())).query(Integer.class).single()).isZero();
    }

    @Then("I am told that my booking was cancelled")
    public void iAmToldThatMyBookingWasCancelled() {
        var types= jdbc.sql("SELECT type FROM notification WHERE account_id = ?")
                .params(UUID.fromString(scenario.accountId())).query(String.class).list();
        assertThat(types).contains("BOOKING_CANCELLED");
    }

    private String myLastBookingStatus() {
        return jdbc.sql("SELECT status FROM booking WHERE account_id = ? ORDER BY created_at DESC LIMIT 1")
                .params(UUID.fromString(scenario.accountId())).query(String.class).single();
    }

    private String state(VehicleType type, String hubAlias) {
        return jdbc.sql("SELECT state FROM vehicle WHERE code = ?")
                .params(scenario.onlyVehicle(type, hubAlias).code()).query(String.class).single();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
