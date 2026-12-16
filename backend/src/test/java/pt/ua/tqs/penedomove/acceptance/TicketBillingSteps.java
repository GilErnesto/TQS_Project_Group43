package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.maintenance.Billing;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for US10.5, as the logged in admin: PUT /api/admin/tickets/{id}/billing. Tickets are named by their vehicle,
 * and found whatever their status. The riders of a scenario are named; each one's trip is remembered by name.
 */
public class TicketBillingSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final Map<String, String> tripsByRider= new HashMap<>();

    public TicketBillingSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
    }

    @Given("a user named {string} rode the {vehicleType} at {string} {int} day(s) ago")
    public void aUserRodeTheVehicle(String name, VehicleType type, String hubAlias, int days) {
        var rider= scenario.fixtures().staff(name, "USER", "ACTIVE");
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var started= Instant.now().minus(Duration.ofDays(days)).truncatedTo(ChronoUnit.MICROS);
        tripsByRider.put(name, scenario.fixtures().endedTrip(
                vehicle.code(), vehicle.hub().code(), rider.id(), started, started.plus(Duration.ofHours(1))));
    }

    @Given("the {vehicleType} at {string} has a ticket opened {int} day(s) ago that was closed {int} day(s) ago")
    public void hasAClosedTicket(VehicleType type, String hubAlias, int openedDaysAgo, int closedDaysAgo) {
        var now= Instant.now();
        scenario.fixtures().ticket(scenario.onlyVehicle(type, hubAlias).code(),
                now.minus(Duration.ofDays(openedDaysAgo)).plus(Duration.ofHours(24)),
                now.minus(Duration.ofDays(closedDaysAgo)));
    }

    @When("I mark the ticket of the {vehicleType} at {string} as {billing}")
    public void iMarkTheTicket(VehicleType type, String hubAlias, Billing billing) throws Exception {
        scenario.lastResult(mvc.perform(put("/api/admin/tickets/%s/billing".formatted(ticketOf(type, hubAlias)))
                        .with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"billing\": \"%s\"}".formatted(billing.name())))
                .andReturn());
    }

    @Then("the ticket of the {vehicleType} at {string} is charged to the trip of {string}")
    public void theTicketIsChargedToTheTripOf(VehicleType type, String hubAlias, String rider) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).as("marking the ticket").isEqualTo(HttpStatus.OK.value());
        var trip= tripsByRider.get(rider);
        assertThat(trip).as("a trip of %s from a Given step", rider).isNotNull();
        assertThat((String) JsonPath.read(body(result), "$.billing")).isEqualTo("CHARGED");
        assertThat((String) JsonPath.read(body(result), "$.chargedTrip.id")).isEqualTo(trip);
        assertThat((String) JsonPath.read(body(result), "$.chargedTrip.user.name")).isEqualTo(rider);
        var stored= ticket(type, hubAlias);
        assertThat(stored).containsEntry("billing", "CHARGED").containsEntry("trip", trip);
    }

    @Then("the ticket of the {vehicleType} at {string} is {billing} and linked to no trip")
    public void theTicketIsMarkedAndLinkedToNoTrip(VehicleType type, String hubAlias, Billing billing) {
        var stored= ticket(type, hubAlias);
        assertThat(stored).containsEntry("billing", billing.name());
        assertThat(stored.get("trip")).isNull();
    }

    @Then("marking the ticket is refused with {string}")
    public void markingTheTicketIsRefusedWith(String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    private Map<String, Object> ticket(VehicleType type, String hubAlias) {
        return jdbc.sql("""
                        SELECT t.billing, CAST(t.charged_trip_id AS text) AS trip
                        FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .params(scenario.onlyVehicle(type, hubAlias).code())
                .query()
                .singleRow();
    }

    private String ticketOf(VehicleType type, String hubAlias) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .params(scenario.onlyVehicle(type, hubAlias).code())
                .query(String.class)
                .single();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
