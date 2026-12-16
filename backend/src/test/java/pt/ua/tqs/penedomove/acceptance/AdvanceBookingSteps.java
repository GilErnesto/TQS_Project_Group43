package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for US8.3: bookings with a start time (POST /api/user/bookings with startAt), cancelling them (DELETE
 * /api/user/bookings/current) and immediate use without a booking (POST /api/user/trips with the vehicle).
 */
public class AdvanceBookingSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private Instant requestedStart;

    public AdvanceBookingSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("I have booked the {vehicleType} at {string} for {int} hour(s) from now")
    public void iHaveBookedForHours(VehicleType type, String hubAlias, int hours) throws Exception {
        iBookFor(type, hubAlias, Duration.ofHours(hours));
        assertThat(scenario.lastResult().getResponse().getStatus()).as("booking").isEqualTo(HttpStatus.CREATED.value());
    }

    @Given("I have booked the {vehicleType} at {string} for {int} minutes from now")
    public void iHaveBookedForMinutes(VehicleType type, String hubAlias, int minutes) throws Exception {
        iBookFor(type, hubAlias, Duration.ofMinutes(minutes));
        assertThat(scenario.lastResult().getResponse().getStatus()).as("booking").isEqualTo(HttpStatus.CREATED.value());
    }

    @When("I book the {vehicleType} at {string} for {int} hours from now")
    public void iBookForHours(VehicleType type, String hubAlias, int hours) throws Exception {
        iBookFor(type, hubAlias, Duration.ofHours(hours));
    }

    @When("I cancel my booking")
    public void iCancelMyBooking() throws Exception {
        scenario.lastResult(mvc.perform(delete("/api/user/bookings/current").with(csrf()).session(scenario.session()))
                .andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).as("cancellation").isEqualTo(HttpStatus.OK.value());
    }

    @When("I start using the {vehicleType} at {string} without a booking")
    public void iStartUsingWithoutABooking(VehicleType type, String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/user/trips").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"%s\",\"vehicleCode\":\"%s\"}".formatted(scenario.hub(hubAlias).code(),
                                scenario.onlyVehicle(type, hubAlias).code())))
                .andReturn());
    }

    @Then("my booking starts in {int} hours and is held for {int} minutes after that")
    public void myBookingStartsInAndIsHeld(int hours, int minutes) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
        var body= body(result);
        var startAt= Instant.parse(JsonPath.read(body, "$.startAt"));
        assertThat(startAt).isEqualTo(requestedStart);
        assertThat(Instant.parse((String) JsonPath.read(body, "$.holdUntil"))).isEqualTo(startAt.plus(Duration.ofMinutes(minutes)));
    }

    @Then("the booking is not accepted, with the message {string}")
    public void theBookingIsNotAccepted(String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    @Then("the trip is refused because I booked the {vehicleType} at {string}")
    public void theTripIsRefusedBecauseIBooked(VehicleType type, String hubAlias) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(
                "You have booked vehicle %s. Use it, or cancel the booking first.".formatted(scenario.onlyVehicle(type, hubAlias).code()));
    }

    private void iBookFor(VehicleType type, String hubAlias, Duration ahead) throws Exception {
        requestedStart= Instant.now().plus(ahead).truncatedTo(ChronoUnit.SECONDS);
        scenario.lastResult(mvc.perform(post("/api/user/bookings").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\",\"startAt\":\"%s\"}".formatted(
                                scenario.onlyVehicle(type, hubAlias).code(), requestedStart)))
                .andReturn());
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
