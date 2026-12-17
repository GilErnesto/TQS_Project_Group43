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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public class ResidentBackofficeSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final ResidentService residents;
    private final Map<String, String> requestsByName= new HashMap<>();

    public ResidentBackofficeSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, ResidentService residents) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.residents= residents;
    }

    @Given("my resident request for the client of {string} was rejected")
    public void myRequestWasRejected(String hubAlias) {
        var clientId= scenario.hub(hubAlias).clientId();
        residents.reject(clientId, residents.request(scenario.accountId(), clientId).id());
    }

    @Given("a resident request of {string} for the client of {string} is pending")
    public void aResidentRequestIsPending(String name, String hubAlias) {
        var accountId= UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO account (id, name, email, password_hash, role, status)
                        VALUES (?, ?, ?, 'hash', 'USER', 'ACTIVE')""")
                .params(accountId, name, accountId + "@rider.test")
                .update();
        var request= residents.request(accountId.toString(), scenario.hub(hubAlias).clientId());
        requestsByName.put(name, request.id());
    }

    @When("I request resident status for the client of {string}")
    public void iRequestResidentStatus(String hubAlias) throws Exception {
        requestResidentStatus(scenario.hub(hubAlias).clientId());
    }

    @When("I request resident status for a client that does not exist")
    public void iRequestResidentStatusForAnUnknownClient() throws Exception {
        requestResidentStatus(UUID.randomUUID().toString());
    }

    @When("I look at the vehicles of the client of {string}")
    public void iLookAtTheVehicles(String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/user/vehicles").param("clientId", scenario.hub(hubAlias).clientId())
                        .session(scenario.session()))
                .andReturn());
    }

    @When("I open the vehicles of my organisation")
    public void iOpenTheVehicles() throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/vehicles").session(scenario.session())).andReturn());
    }

    @When("I open the hubs of my organisation")
    public void iOpenTheHubs() throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/hubs").session(scenario.session())).andReturn());
    }

    @When("I open the {vehicleType} at {string} in the backoffice")
    public void iOpenTheVehicle(VehicleType type, String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/vehicles/" + scenario.onlyVehicle(type, hubAlias).code())
                        .session(scenario.session()))
                .andReturn());
    }

    @When("I open the hub {string} in the backoffice")
    public void iOpenTheHub(String hubAlias) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/hubs/" + scenario.hub(hubAlias).code())
                        .session(scenario.session()))
                .andReturn());
    }

    @When("I approve the resident request of {string}")
    public void iApprove(String name) throws Exception {
        decide(name, "approve");
    }

    @When("I reject the resident request of {string}")
    public void iReject(String name) throws Exception {
        decide(name, "reject");
    }

    @Then("the resident request is created")
    public void theRequestIsCreated() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
    }

    @Then("my resident request for the client of {string} is pending")
    public void myRequestIsPending(String hubAlias) throws Exception {
        var result= mvc.perform(get("/api/user/resident-requests").session(scenario.session())).andReturn();
        List<String> statuses= JsonPath.read(body(result),
                "$[?(@.clientId == '%s')].status".formatted(scenario.hub(hubAlias).clientId()));
        assertThat(statuses).filteredOn("PENDING"::equals).hasSize(1);
    }

    @Then("I see only {vehicleType}s")
    public void iSeeOnly(VehicleType type) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(HttpStatus.OK.value());
        List<String> types= JsonPath.read(body(result), "$[*].type");
        assertThat(types).isNotEmpty().allMatch(type.name()::equals);
    }

    @Then("the list shows the {vehicleType} at {string} but not the {vehicleType} at {string}")
    public void theListShowsTheVehicle(VehicleType shown, String shownHub, VehicleType hidden, String hiddenHub)
            throws Exception {
        List<String> ids= JsonPath.read(body(ok()), "$[*].id");
        assertThat(ids).contains(scenario.onlyVehicle(shown, shownHub).code())
                .doesNotContain(scenario.onlyVehicle(hidden, hiddenHub).code());
    }

    @Then("the list shows the hub {string} but not {string}")
    public void theListShowsTheHub(String shownHub, String hiddenHub) throws Exception {
        List<String> codes= JsonPath.read(body(ok()), "$[*].code");
        assertThat(codes).contains(scenario.hub(shownHub).code()).doesNotContain(scenario.hub(hiddenHub).code());
    }

    @Then("the backoffice answers with status {int}")
    public void theBackofficeAnswers(int status) {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(status);
    }

    @Then("the vehicle is shown at the hub {string}")
    public void theVehicleIsShownAt(String hubAlias) throws Exception {
        assertThat((String) JsonPath.read(body(scenario.lastResult()), "$.hubCode"))
                .isEqualTo(scenario.hub(hubAlias).code());
    }

    @Then("the resident request of {string} is {word}")
    public void theRequestIs(String name, String status) {
        assertThat(jdbc.sql("SELECT status FROM resident_request WHERE id = CAST(? AS uuid)")
                .params(requestsByName.get(name)).query(String.class).single())
                .isEqualTo(status.toUpperCase(Locale.ROOT));
    }

    @Then("the users of my organisation include {string}")
    public void theUsersInclude(String name) throws Exception {
        var result= mvc.perform(get("/api/client/users").session(scenario.session())).andReturn();
        List<String> names= JsonPath.read(body(result), "$[*].name");
        assertThat(names).contains(name);
    }

    private void requestResidentStatus(String clientId) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/user/resident-requests").with(csrf())
                        .session(scenario.session()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"%s\"}".formatted(clientId)))
                .andReturn());
    }

    private void decide(String name, String action) throws Exception {
        assertThat(requestsByName).as("a request declared in a Given step").containsKey(name);
        scenario.lastResult(mvc.perform(post("/api/client/resident-requests/%s/%s".formatted(
                                requestsByName.get(name), action))
                        .with(csrf()).session(scenario.session()))
                .andReturn());
    }

    private MvcResult ok() {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        return result;
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
