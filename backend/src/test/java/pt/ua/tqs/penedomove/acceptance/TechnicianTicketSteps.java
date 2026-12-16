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
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for US10.3, as the logged in technician: GET /api/technician/tickets and
 * POST /api/technician/tickets/{id}/assign-to-me. The lists are checked by the steps of US10.2, which read the last
 * result. Tickets are named by their vehicle.
 */
public class TechnicianTicketSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;

    public TechnicianTicketSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
    }

    @Given("the ticket of the {vehicleType} at {string} is assigned to a technician named {string}")
    public void theTicketIsAssignedToATechnicianNamed(VehicleType type, String hubAlias, String name) {
        var technician= scenario.fixtures().staff(name, "TECHNICIAN", "ACTIVE");
        jdbc.sql("""
                        UPDATE maintenance_ticket SET status = 'ASSIGNED', assignee_id = CAST(? AS uuid), version = version + 1
                        WHERE id = CAST(? AS uuid)""")
                .params(technician.id(), ticketOf(type, hubAlias))
                .update();
    }

    @When("I list the open tickets as a technician")
    public void iListTheOpenTicketsAsATechnician() throws Exception {
        var result= mvc.perform(get("/api/technician/tickets").session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).as("listing the tickets").isEqualTo(HttpStatus.OK.value());
        scenario.lastResult(result);
    }

    @When("I take the ticket of the {vehicleType} at {string}")
    public void iTakeTheTicket(VehicleType type, String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/technician/tickets/%s/assign-to-me".formatted(ticketOf(type, hubAlias)))
                        .with(csrf()).session(scenario.session()))
                .andReturn());
    }

    @Then("the ticket of the {vehicleType} at {string} shows its vehicle, its hub, the fault {string} and about {int} minutes left")
    public void theTicketShowsWhatTheTechnicianNeeds(VehicleType type, String hubAlias, String fault, int minutes)
            throws Exception {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var ticket= listed(type, hubAlias);
        assertThat(ticket).containsEntry("vehicleCode", vehicle.code());
        assertThat(ticket).containsEntry("hubCode", vehicle.hub().code());
        assertThat(ticket).containsEntry("faultCode", fault);
        assertThat(ticket.get("slaDeadline")).isNotNull();
        assertThat(((Number) ticket.get("timeLeft")).longValue()).isBetween(minutes - 2L, (long) minutes);
    }

    @Then("the ticket of the {vehicleType} at {string} is assigned to me")
    public void theTicketIsAssignedToMe(VehicleType type, String hubAlias) throws Exception {
        assertThat(scenario.lastResult().getResponse().getStatus()).as("taking the ticket").isEqualTo(HttpStatus.OK.value());
        iListTheOpenTicketsAsATechnician();
        var ticket= listed(type, hubAlias);
        assertThat(ticket).containsEntry("status", "ASSIGNED");
        assertThat(((Map<?, ?>) ticket.get("assignee")).get("id")).isEqualTo(scenario.accountId());
    }

    @Then("taking the ticket is refused with {string}")
    public void takingTheTicketIsRefusedWith(String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    @Then("the ticket of the {vehicleType} at {string} is still assigned to {string}")
    public void theTicketIsStillAssignedTo(VehicleType type, String hubAlias, String name) {
        var assignee= jdbc.sql("""
                        SELECT a.name FROM maintenance_ticket t JOIN account a ON a.id = t.assignee_id
                        WHERE t.id = CAST(? AS uuid)""")
                .params(ticketOf(type, hubAlias))
                .query(String.class)
                .single();
        assertThat(assignee).isEqualTo(name);
    }

    private Map<String, Object> listed(VehicleType type, String hubAlias) throws Exception {
        var id= ticketOf(type, hubAlias);
        List<Map<String, Object>> all= JsonPath.read(body(scenario.lastResult()), "$");
        var matching= all.stream().filter(t -> id.equals(t.get("id"))).toList();
        assertThat(matching).as("the ticket of the %s at %s in the list", type, hubAlias).hasSize(1);
        return matching.getFirst();
    }

    private String ticketOf(VehicleType type, String hubAlias) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ? AND t.status IN ('OPEN', 'ASSIGNED')""")
                .params(scenario.onlyVehicle(type, hubAlias).code())
                .query(String.class)
                .single();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
