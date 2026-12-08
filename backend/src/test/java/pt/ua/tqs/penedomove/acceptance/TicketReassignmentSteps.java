package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.maintenance.Urgency;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for US10.2, as the logged in admin: GET /api/admin/tickets, PUT /api/admin/tickets/{id}/assignee and
 * GET /api/admin/tickets/{id}/assignments. Tickets are named by their vehicle, as in the steps of US10.1. The list
 * also holds tickets other scenarios and tests left behind, so the steps only look at this scenario's tickets.
 */
public class TicketReassignmentSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final Map<String, Fixtures.Staff> accounts= new HashMap<>();
    private Instant reassignedFrom;

    public TicketReassignmentSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
    }

    @Given("the {vehicleType} at {string} has an open {severity} ticket due in {int} hour(s)")
    public void hasAnOpenTicketDueIn(VehicleType type, String hubAlias, Severity severity, int hours) {
        scenario.fixtures().openTicket(scenario.onlyVehicle(type, hubAlias).code(), severity.name(),
                Instant.now().plus(Duration.ofHours(hours)));
    }

    @Given("the {vehicleType} at {string} has an open {severity} ticket that was due {int} hour(s) ago")
    public void hasAnOpenTicketThatWasDue(VehicleType type, String hubAlias, Severity severity, int hours) {
        scenario.fixtures().openTicket(scenario.onlyVehicle(type, hubAlias).code(), severity.name(),
                Instant.now().minus(Duration.ofHours(hours)));
    }

    @Given("a technician named {string}")
    public void aTechnicianNamed(String name) {
        accounts.put(name, scenario.fixtures().staff(name, "TECHNICIAN", "ACTIVE"));
    }

    @Given("a user named {string}")
    public void aUserNamed(String name) {
        accounts.put(name, scenario.fixtures().staff(name, "USER", "ACTIVE"));
    }

    @When("I list the open tickets of all clients")
    public void iListTheOpenTicketsOfAllClients() throws Exception {
        var result= mvc.perform(get("/api/admin/tickets").session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).as("listing the tickets").isEqualTo(HttpStatus.OK.value());
        scenario.lastResult(result);
    }

    @When("I reassign the ticket of the {vehicleType} at {string} to {string}")
    public void iReassignTheTicketTo(VehicleType type, String hubAlias, String name) throws Exception {
        assertThat(accounts).as("an account named in a Given step").containsKey(name);
        reassignedFrom= Instant.now().truncatedTo(ChronoUnit.MICROS);
        scenario.lastResult(mvc.perform(put("/api/admin/tickets/%s/assignee".formatted(ticketOf(type, hubAlias)))
                        .with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":\"%s\"}".formatted(accounts.get(name).id())))
                .andReturn());
    }

    @Then("the tickets are listed in this order, each with the client of its vehicle:")
    public void theTicketsAreListedInThisOrder(DataTable vehicles) throws Exception {
        var expectedIds= vehicles.asLists().stream()
                .map(row -> ticketOf(vehicleType(row.get(0)), row.get(1)))
                .toList();
        var listed= listedTickets().stream().filter(t -> expectedIds.contains((String) t.get("id"))).toList();
        assertThat(listed).extracting(t -> t.get("id")).containsExactlyElementsOf(expectedIds);
        for (int i= 0; i < listed.size(); i++) {
            var hub= scenario.hub(vehicles.asLists().get(i).get(1));
            assertThat(listed.get(i)).containsEntry("clientName", clientName(hub.clientId()));
        }
    }

    @Then("the ticket of the {vehicleType} at {string} is highlighted as {highlight}")
    public void theTicketIsHighlightedAs(VehicleType type, String hubAlias, Urgency urgency) throws Exception {
        assertThat(listed(type, hubAlias)).containsEntry("urgency", urgency.name());
    }

    @Then("the ticket of the {vehicleType} at {string} is not highlighted")
    public void theTicketIsNotHighlighted(VehicleType type, String hubAlias) throws Exception {
        assertThat(listed(type, hubAlias)).containsEntry("urgency", Urgency.ON_TRACK.name());
    }

    @Then("the ticket of the {vehicleType} at {string} is assigned to {string}")
    public void theTicketIsAssignedTo(VehicleType type, String hubAlias, String name) throws Exception {
        assertThat(scenario.lastResult().getResponse().getStatus()).as("the reassignment").isEqualTo(HttpStatus.OK.value());
        iListTheOpenTicketsOfAllClients();
        var ticket= listed(type, hubAlias);
        assertThat(ticket).containsEntry("status", "ASSIGNED");
        assertThat(ticket.get("assignee")).isEqualTo(Map.of("id", accounts.get(name).id(), "name", name));
    }

    @Then("the history of the ticket of the {vehicleType} at {string} shows that I assigned it to {string} just now")
    public void theHistoryShowsThatIAssignedIt(VehicleType type, String hubAlias, String name) throws Exception {
        var history= history(type, hubAlias);
        assertThat(history).hasSize(1);
        var change= history.getFirst();
        assertThat(change.get("from")).isNull();
        assertThat(change.get("to")).isEqualTo(Map.of("id", accounts.get(name).id(), "name", name));
        assertThat(((Map<?, ?>) change.get("changedBy")).get("id")).isEqualTo(scenario.accountId());
        assertThat(Instant.parse((String) change.get("changedAt"))).isBetween(reassignedFrom, Instant.now());
    }

    @Then("the reassignment is refused with {string}")
    public void theReassignmentIsRefusedWith(String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    @Then("the ticket of the {vehicleType} at {string} has no assignment history")
    public void theTicketHasNoAssignmentHistory(VehicleType type, String hubAlias) throws Exception {
        assertThat(history(type, hubAlias)).isEmpty();
    }

    private Map<String, Object> listed(VehicleType type, String hubAlias) throws Exception {
        var id= ticketOf(type, hubAlias);
        var matching= listedTickets().stream().filter(t -> id.equals(t.get("id"))).toList();
        assertThat(matching).as("the ticket of the %s at %s in the list", type, hubAlias).hasSize(1);
        return matching.getFirst();
    }

    private List<Map<String, Object>> listedTickets() throws Exception {
        return JsonPath.read(body(scenario.lastResult()), "$");
    }

    private List<Map<String, Object>> history(VehicleType type, String hubAlias) throws Exception {
        var result= mvc.perform(get("/api/admin/tickets/%s/assignments".formatted(ticketOf(type, hubAlias)))
                        .session(scenario.session()))
                .andReturn();
        assertThat(result.getResponse().getStatus()).as("reading the history").isEqualTo(HttpStatus.OK.value());
        return JsonPath.read(body(result), "$");
    }

    private String ticketOf(VehicleType type, String hubAlias) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ? AND t.status IN ('OPEN', 'ASSIGNED')""")
                .params(scenario.onlyVehicle(type, hubAlias).code())
                .query(String.class)
                .single();
    }

    private String clientName(String clientId) {
        return jdbc.sql("SELECT name FROM client WHERE id = CAST(? AS uuid)").params(clientId).query(String.class).single();
    }

    private static VehicleType vehicleType(String readable) {
        return VehicleType.valueOf(readable.toUpperCase(Locale.ROOT).replace('-', '_'));
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
