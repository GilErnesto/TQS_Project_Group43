package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for US10.4, as the logged in technician: POST /api/technician/tickets/{id}/assign-to-me and
 * POST /api/technician/tickets/{id}/close. Tickets are named by their vehicle, and found whatever their status,
 * because a closed ticket is no longer open.
 */
public class TicketClosingSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;

    public TicketClosingSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
    }

    @Given("I took the ticket of the {vehicleType} at {string}")
    public void iTookTheTicket(VehicleType type, String hubAlias) throws Exception {
        var result= mvc.perform(post("/api/technician/tickets/%s/assign-to-me".formatted(ticketOf(type, hubAlias)))
                        .with(csrf()).session(scenario.session()))
                .andReturn();
        assertThat(result.getResponse().getStatus()).as("taking the ticket").isEqualTo(HttpStatus.OK.value());
    }

    @When("I close the ticket of the {vehicleType} at {string} with the repair {string} and the cause {string}")
    public void iCloseTheTicket(VehicleType type, String hubAlias, String repair, String cause) throws Exception {
        var body= Map.of("repairNotes", repair, "damageCause", cause);
        scenario.lastResult(mvc.perform(post("/api/technician/tickets/%s/close".formatted(ticketOf(type, hubAlias)))
                        .with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new tools.jackson.databind.json.JsonMapper().writeValueAsString(body)))
                .andReturn());
    }

    @Then("the ticket of the {vehicleType} at {string} is closed with the repair {string} and the cause {string}")
    public void theTicketIsClosedWith(VehicleType type, String hubAlias, String repair, String cause) {
        assertThat(scenario.lastResult().getResponse().getStatus()).as("closing the ticket").isEqualTo(HttpStatus.OK.value());
        var ticket= ticket(type, hubAlias);
        assertThat(ticket).containsEntry("status", "CLOSED")
                .containsEntry("repair_notes", repair)
                .containsEntry("damage_cause", cause);
        assertThat(ticket.get("closed_at")).isNotNull();
    }

    @Then("the ticket of the {vehicleType} at {string} is not closed")
    public void theTicketIsNotClosed(VehicleType type, String hubAlias) {
        assertThat(ticket(type, hubAlias).get("status")).isNotEqualTo("CLOSED");
    }

    @Then("the ticket of the {vehicleType} at {string} records that it was closed within the SLA deadline")
    public void theTicketWasClosedWithinTheSla(VehicleType type, String hubAlias) throws Exception {
        assertClosedWithinSla(type, hubAlias, true);
    }

    @Then("the ticket of the {vehicleType} at {string} records that it was closed after the SLA deadline")
    public void theTicketWasClosedAfterTheSla(VehicleType type, String hubAlias) throws Exception {
        assertClosedWithinSla(type, hubAlias, false);
    }

    @Then("the state of the {vehicleType} at {string} is {vehicleState}")
    public void theStateOfTheVehicleIs(VehicleType type, String hubAlias, VehicleState state) {
        var current= jdbc.sql("SELECT state FROM vehicle WHERE code = ?")
                .params(scenario.onlyVehicle(type, hubAlias).code())
                .query(String.class)
                .single();
        assertThat(current).isEqualTo(state.name());
    }

    @Then("closing the ticket is refused as a conflict with {string}")
    public void closingIsRefusedAsAConflict(String message) throws Exception {
        assertRefused(HttpStatus.CONFLICT, message);
    }

    @Then("closing the ticket is refused as invalid with {string}")
    public void closingIsRefusedAsInvalid(String message) throws Exception {
        assertRefused(HttpStatus.BAD_REQUEST, message);
    }

    private void assertClosedWithinSla(VehicleType type, String hubAlias, boolean within) throws Exception {
        assertThat(scenario.lastResult().getResponse().getStatus()).as("closing the ticket").isEqualTo(HttpStatus.OK.value());
        assertThat((Boolean) JsonPath.read(body(scenario.lastResult()), "$.closedWithinSla")).isEqualTo(within);
        assertThat(ticket(type, hubAlias)).containsEntry("closed_within_sla", within);
    }

    private void assertRefused(HttpStatus status, String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(status.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    private Map<String, Object> ticket(VehicleType type, String hubAlias) {
        return jdbc.sql("""
                        SELECT t.status, t.repair_notes, t.damage_cause, t.closed_at, t.closed_within_sla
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
