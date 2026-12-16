package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.maintenance.TicketStatus;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for US10.6, as a client manager: GET /api/client/tickets and GET /api/client/tickets/{id}. Tickets are named
 * by their vehicle, and found whatever their status.
 */
public class ClientTicketSteps {

    private static final String PASSWORD= "correct-horse";

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;

    public ClientTicketSteps(
            ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, AccountRepository accounts, PasswordEncoder encoder) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.accounts= accounts;
        this.encoder= encoder;
    }

    @Given("I am logged in as a client manager of the client of {string}")
    public void iAmLoggedInAsAClientManagerOf(String hubAlias) throws Exception {
        var email= "manager-" + UUID.randomUUID() + "@acceptance.test";
        var accountId= UUID.randomUUID().toString();
        accounts.add(new Account(accountId, "Acceptance manager", email, encoder.encode(PASSWORD),
                Role.CLIENT_MANAGER, scenario.hub(hubAlias).clientId(), AccountStatus.ACTIVE));
        scenario.accountId(accountId);
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        scenario.session((MockHttpSession) result.getRequest().getSession(false));
    }

    @Given("the {vehicleType} at {string} has a ticket due {int} hour(s) ago that was closed {int} hour(s) ago")
    public void hasAClosedTicket(VehicleType type, String hubAlias, int dueHoursAgo, int closedHoursAgo) {
        var now= Instant.now();
        scenario.fixtures().ticket(scenario.onlyVehicle(type, hubAlias).code(),
                now.minus(Duration.ofHours(dueHoursAgo)), now.minus(Duration.ofHours(closedHoursAgo)));
    }

    @Given("the closed ticket of the {vehicleType} at {string} records the repair {string} and the cause {string}")
    public void theClosedTicketRecords(VehicleType type, String hubAlias, String repair, String cause) {
        jdbc.sql("UPDATE maintenance_ticket SET repair_notes = ?, damage_cause = ? WHERE id = CAST(? AS uuid)")
                .params(repair, cause, ticketOf(type, hubAlias))
                .update();
    }

    @When("I list the tickets of my organisation")
    public void iListTheTickets() throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/tickets").session(scenario.session())).andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).as("listing the tickets")
                .isEqualTo(HttpStatus.OK.value());
    }

    @When("I list the open tickets of my organisation")
    public void iListTheOpenTickets() throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/tickets").param("status", "OPEN,ASSIGNED")
                .session(scenario.session())).andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).as("listing the open tickets")
                .isEqualTo(HttpStatus.OK.value());
    }

    @When("I open the ticket of the {vehicleType} at {string}")
    public void iOpenTheTicket(VehicleType type, String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/tickets/%s".formatted(ticketOf(type, hubAlias)))
                .session(scenario.session())).andReturn());
    }

    @When("I try to change the ticket of the {vehicleType} at {string}")
    public void iTryToChangeTheTicket(VehicleType type, String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(put("/api/client/tickets/%s".formatted(ticketOf(type, hubAlias)))
                        .with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn());
    }

    @Then("the ticket of the {vehicleType} at {string} is listed as {ticketStatus}")
    public void theTicketIsListedAs(VehicleType type, String hubAlias, TicketStatus status) throws Exception {
        var ticket= listed(type, hubAlias);
        assertThat(ticket).containsEntry("status", status.name());
        assertThat(ticket.get("slaDeadline")).as("the deadline").isNotNull();
    }

    @Then("the ticket of the {vehicleType} at {string} shows no SLA result yet")
    public void theTicketShowsNoSlaResult(VehicleType type, String hubAlias) throws Exception {
        assertThat(listed(type, hubAlias).get("closedWithinSla")).isNull();
    }

    @Then("the ticket of the {vehicleType} at {string} is listed as closed within the SLA")
    public void theTicketWasClosedWithinTheSla(VehicleType type, String hubAlias) throws Exception {
        var ticket= listed(type, hubAlias);
        assertThat(ticket).containsEntry("status", "CLOSED").containsEntry("closedWithinSla", true);
    }

    @Then("the ticket of the {vehicleType} at {string} is listed as closed after the SLA deadline")
    public void theTicketWasClosedAfterTheSla(VehicleType type, String hubAlias) throws Exception {
        var ticket= listed(type, hubAlias);
        assertThat(ticket).containsEntry("status", "CLOSED").containsEntry("closedWithinSla", false);
    }

    @Then("the ticket of the {vehicleType} at {string} is not listed")
    public void theTicketIsNotListed(VehicleType type, String hubAlias) throws Exception {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        assertThat(listedTickets()).extracting(ticket -> ticket.get("vehicleCode")).doesNotContain(code);
    }

    @Then("the ticket shows the repair {string} and the cause {string}")
    public void theTicketShowsTheRepairAndTheCause(String repair, String cause) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat((String) JsonPath.read(body(result), "$.repairNotes")).isEqualTo(repair);
        assertThat((String) JsonPath.read(body(result), "$.damageCause")).isEqualTo(cause);
    }

    @Then("the ticket is not found")
    public void theTicketIsNotFound() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    @Then("changing the ticket is not allowed")
    public void changingTheTicketIsNotAllowed() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED.value());
    }

    private Map<String, Object> listed(VehicleType type, String hubAlias) throws Exception {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        var matching= listedTickets().stream().filter(ticket -> code.equals(ticket.get("vehicleCode"))).toList();
        assertThat(matching).as("the ticket of the %s at %s in the list", type, hubAlias).hasSize(1);
        return matching.getFirst();
    }

    private List<Map<String, Object>> listedTickets() throws Exception {
        return JsonPath.read(body(scenario.lastResult()), "$");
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
