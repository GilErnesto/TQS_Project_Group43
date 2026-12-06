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
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for the maintenance tickets of US10.1: POST /api/technician/tickets, POST /api/technician/alerts/{id}/ticket
 * and GET /api/technician/tickets/{id}, as the logged in technician.
 */
public class MaintenanceTicketSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private String firstTicketId;
    private String alertId;
    private String ticketId;

    public MaintenanceTicketSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
    }

    @Given("I opened a {severity} ticket for the {vehicleType} at {string} with the fault {string}")
    public void iOpenedATicket(Severity severity, VehicleType type, String hubAlias, String faultCode) throws Exception {
        iOpenATicket(severity, type, hubAlias, faultCode);
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
        firstTicketId= ticketId;
    }

    @When("I open a {severity} ticket for the {vehicleType} at {string} with the fault {string}")
    public void iOpenATicket(Severity severity, VehicleType type, String hubAlias, String faultCode) throws Exception {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var result= mvc.perform(post("/api/technician/tickets").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleCode\":\"%s\",\"faultCode\":\"%s\",\"severity\":\"%s\"}"
                                .formatted(vehicle.code(), faultCode, severity)))
                .andReturn();
        scenario.lastResult(result);
        if (result.getResponse().getStatus() == HttpStatus.CREATED.value()) {
            ticketId= JsonPath.read(body(result), "$.id");
        }
    }

    @When("I open a {severity} ticket from the alert of the {vehicleType} at {string}")
    public void iOpenATicketFromTheAlert(Severity severity, VehicleType type, String hubAlias) throws Exception {
        alertId= openAlertOf(scenario.onlyVehicle(type, hubAlias).code());
        var result= mvc.perform(post("/api/technician/alerts/%s/ticket".formatted(alertId)).with(csrf())
                        .session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"severity\":\"%s\"}".formatted(severity)))
                .andReturn();
        scenario.lastResult(result);
        assertThat(result.getResponse().getStatus()).as("opening a ticket from the alert").isEqualTo(HttpStatus.OK.value());
        ticketId= JsonPath.read(body(result), "$.ticketId");
    }

    @Then("the ticket is open for the {vehicleType} at {string} with the fault {string}")
    public void theTicketIsOpenFor(VehicleType type, String hubAlias, String faultCode) throws Exception {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var ticket= ticket();
        assertThat(ticket)
                .containsEntry("vehicleCode", vehicle.code())
                .containsEntry("hubCode", vehicle.hub().code())
                .containsEntry("faultCode", faultCode)
                .containsEntry("status", "OPEN");
    }

    @Then("the ticket is due {int} hours after it was opened")
    public void theTicketIsDueHoursAfterItWasOpened(int hours) throws Exception {
        var ticket= ticket();
        var openedAt= Instant.parse((String) ticket.get("openedAt"));
        assertThat(Instant.parse((String) ticket.get("slaDeadline"))).isEqualTo(openedAt.plus(Duration.ofHours(hours)));
    }

    @Then("the alert of the {vehicleType} at {string} is no longer open")
    public void theAlertIsNoLongerOpen(VehicleType type, String hubAlias) throws Exception {
        assertThat(alertId).as("an alert used in a When step").isNotNull();
        var result= mvc.perform(get("/api/technician/alerts").session(scenario.session())).andReturn();
        List<String> openAlerts= JsonPath.read(body(result), "$[*].id");
        assertThat(openAlerts).doesNotContain(alertId);
    }

    @Then("the ticket is refused because the {vehicleType} already has the first ticket open")
    public void theTicketIsRefusedBecauseOfTheFirstTicket(VehicleType type) throws Exception {
        assertThat(firstTicketId).as("a ticket opened in a Given step").isNotNull();
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat((String) JsonPath.read(body(result), "$.message"))
                .isEqualTo("The vehicle already has an open ticket: " + firstTicketId);
    }

    @Then("the {vehicleType} at {string} is in maintenance")
    public void theVehicleIsInMaintenance(VehicleType type, String hubAlias) {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        var state= jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(code).query(String.class).single();
        assertThat(state).isEqualTo("MAINTENANCE");
    }

    private Map<String, Object> ticket() throws Exception {
        assertThat(ticketId).as("a ticket opened in a When step").isNotNull();
        var result= mvc.perform(get("/api/technician/tickets/" + ticketId).session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        return JsonPath.read(body(result), "$");
    }

    private String openAlertOf(String vehicleCode) throws Exception {
        var result= mvc.perform(get("/api/technician/alerts").session(scenario.session())).andReturn();
        List<String> ids= JsonPath.read(body(result), "$[?(@.vehicleId == '%s')].id".formatted(vehicleCode));
        assertThat(ids).as("open alerts of %s", vehicleCode).hasSize(1);
        return ids.getFirst();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
