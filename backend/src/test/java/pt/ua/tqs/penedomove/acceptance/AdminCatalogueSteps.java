package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public class AdminCatalogueSteps {

    private static final double DEFAULT_LAT= 38.5;
    private static final double DEFAULT_LON= -28.6;

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final AccountSteps accountSteps;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final TelemetryHandler telemetry;
    private final Map<String, double[]> hubLocations= new HashMap<>();

    public AdminCatalogueSteps(ScenarioContext scenario, MockMvc mvc, AccountSteps accountSteps,
            AccountRepository accounts, PasswordEncoder encoder, TelemetryHandler telemetry) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.accountSteps= accountSteps;
        this.accounts= accounts;
        this.encoder= encoder;
        this.telemetry= telemetry;
    }

    @Given("the client {string} is registered")
    public void theClientIsRegistered(String name) throws Exception {
        createClient(name, "MUNICIPALITY", 95, 90, 10);
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
    }

    @When("I create the client {string} of the type {word} with the SLA targets {int}% availability and {int}% tickets closed within the SLA and a commission of {int}%")
    public void iCreateTheClient(String name, String type, int availability, int tickets, int commission)
            throws Exception {
        createClient(name, type, availability, tickets, commission);
    }

    @When("I change the client {string} to the name {string} and the SLA targets {int}% availability and {int}% tickets closed within the SLA")
    public void iChangeTheClient(String name, String newName, int availability, int tickets) throws Exception {
        var id= accountSteps.clientNamed(name);
        scenario.lastResult(mvc.perform(put("/api/admin/clients/" + id).with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clientJson(newName, "MUNICIPALITY", availability, tickets, 10)))
                .andReturn());
        accountSteps.rememberClient(newName, id);
    }

    @When("I remove the client {string}")
    public void iRemoveTheClient(String name) throws Exception {
        scenario.lastResult(mvc.perform(delete("/api/admin/clients/" + accountSteps.clientNamed(name)).with(csrf())
                        .session(scenario.session()))
                .andReturn());
    }

    @Given("the client {string} has a hub")
    public void theClientHasAHub(String name) {
        scenario.fixtures().hub(accountSteps.clientNamed(name), 5);
    }

    @Given("the client {string} has a vehicle")
    public void theClientHasAVehicle(String name) {
        var clientId= accountSteps.clientNamed(name);
        scenario.fixtures().vehicle(clientId, scenario.fixtures().hub(clientId, 5), "E_BIKE", "AVAILABLE");
    }

    @Given("the client {string} has a manager {string} with the password {string}")
    public void theClientHasAManager(String name, String email, String password) {
        accounts.add(new Account(UUID.randomUUID().toString(), "Manager", email, encoder.encode(password),
                Role.CLIENT_MANAGER, accountSteps.clientNamed(name), AccountStatus.ACTIVE));
    }

    @Then("the client {string} is registered with the type {word} and the SLA targets {int}% and {int}%")
    public void theClientIsRegisteredWith(String name, String type, int availability, int tickets) throws Exception {
        var clients= listClients();
        List<Map<String, Object>> rows= JsonPath.read(clients, "$[?(@.name == '%s')]".formatted(name));
        assertThat(rows).as("clients named %s", name).hasSize(1);
        assertThat(rows.getFirst()).containsEntry("type", type);
        assertThat(((Number) rows.getFirst().get("slaAvailabilityTargetPct")).doubleValue()).isEqualTo(availability);
        assertThat(((Number) rows.getFirst().get("slaTicketTargetPct")).doubleValue()).isEqualTo(tickets);
    }

    @Then("the client {string} is no longer listed")
    public void theClientIsNoLongerListed(String name) throws Exception {
        List<String> names= JsonPath.read(listClients(), "$[*].name");
        assertThat(names).doesNotContain(name);
    }

    @Then("the history of the client {string} records {word}")
    public void theClientHistoryRecords(String name, String action) throws Exception {
        var result= mvc.perform(get("/api/admin/client-changes").param("clientId", accountSteps.clientNamed(name))
                .session(scenario.session())).andReturn();
        recordsAction(result, action);
    }

    @Given("the hub {string} of the client {string} with capacity {int} exists")
    public void theHubExists(String code, String clientName, int capacity) throws Exception {
        createHub(code, accountSteps.clientNamed(clientName), capacity, DEFAULT_LAT, DEFAULT_LON);
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
    }

    @When("I create the hub {string} of the client {string} with capacity {int} at {double}, {double}")
    public void iCreateTheHub(String code, String clientName, int capacity, double lat, double lon) throws Exception {
        createHub(code, accountSteps.clientNamed(clientName), capacity, lat, lon);
    }

    @When("I create the hub {string} of an unknown client with capacity {int} at {double}, {double}")
    public void iCreateTheHubOfAnUnknownClient(String code, int capacity, double lat, double lon) throws Exception {
        createHub(code, UUID.randomUUID().toString(), capacity, lat, lon);
    }

    @When("I change the hub {string} to capacity {int} at {double}, {double}")
    public void iChangeTheHub(String code, int capacity, double lat, double lon) throws Exception {
        scenario.lastResult(mvc.perform(put("/api/admin/hubs/" + code).with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hub %s\",\"location\":{\"lat\":%s,\"lon\":%s},\"capacity\":%d}"
                                .formatted(code, lat, lon, capacity)))
                .andReturn());
        hubLocations.put(code.toUpperCase(), new double[] {lat, lon});
    }

    @When("I remove the hub {string}")
    public void iRemoveTheHub(String code) throws Exception {
        scenario.lastResult(mvc.perform(delete("/api/admin/hubs/" + code).with(csrf()).session(scenario.session()))
                .andReturn());
    }

    @Then("the hub {string} has capacity {int} at {double}, {double}")
    public void theHubHasCapacity(String code, int capacity, double lat, double lon) throws Exception {
        var result= mvc.perform(get("/api/admin/hubs/" + code).session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(HttpStatus.OK.value());
        var json= body(result);
        assertThat(((Number) JsonPath.read(json, "$.capacity")).intValue()).isEqualTo(capacity);
        assertThat(((Number) JsonPath.read(json, "$.location.lat")).doubleValue()).isEqualTo(lat);
        assertThat(((Number) JsonPath.read(json, "$.location.lon")).doubleValue()).isEqualTo(lon);
    }

    @Then("the hub {string} no longer exists")
    public void theHubNoLongerExists(String code) throws Exception {
        var result= mvc.perform(get("/api/admin/hubs/" + code).session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    @Then("the history of the hub {string} records {word}")
    public void theHubHistoryRecords(String code, String action) throws Exception {
        var result= mvc.perform(get("/api/admin/hub-changes").param("hubCode", code).session(scenario.session()))
                .andReturn();
        recordsAction(result, action);
    }

    @Then("the removal is accepted")
    public void theRemovalIsAccepted() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
    }

    @Given("the {vehicleType} {string} is registered at the hub {string} of the client {string}")
    public void theVehicleIsRegistered(VehicleType type, String code, String hubCode, String clientName)
            throws Exception {
        registerVehicle(code, type.name(), "City", accountSteps.clientNamed(clientName), hubCode);
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.CREATED.value());
    }

    @When("I register the {vehicleType} {string} with the model {string} of the client {string} at the hub {string}")
    public void iRegisterTheVehicle(VehicleType type, String code, String model, String clientName, String hubCode)
            throws Exception {
        registerVehicle(code, type.name(), model, accountSteps.clientNamed(clientName), hubCode);
    }

    @When("I register the {vehicleType} {string} with the model {string} of an unknown client at the hub {string}")
    public void iRegisterTheVehicleOfAnUnknownClient(VehicleType type, String code, String model, String hubCode)
            throws Exception {
        registerVehicle(code, type.name(), model, UUID.randomUUID().toString(), hubCode);
    }

    @When("a reading arrives for the vehicle {string} with {int}% battery")
    public void aReadingArrives(String code, int battery) throws Exception {
        var vehicle= vehicle(code);
        var hubCode= (String) JsonPath.read(vehicle, "$.hubCode");
        var location= hubLocations.getOrDefault(hubCode, new double[] {DEFAULT_LAT, DEFAULT_LON});
        telemetry.handle(new TelemetryReading(code, Instant.now(), battery, location[0], location[1], hubCode, true,
                null));
    }

    @Then("the vehicle {string} is registered with the type {vehicleType}, the model {string} and the hub {string}")
    public void theVehicleIsRegisteredWith(String code, VehicleType type, String model, String hubCode)
            throws Exception {
        var json= vehicle(code);
        assertThat((String) JsonPath.read(json, "$.type")).isEqualTo(type.name());
        assertThat((String) JsonPath.read(json, "$.model")).isEqualTo(model);
        assertThat((String) JsonPath.read(json, "$.hubCode")).isEqualTo(hubCode);
    }

    @Then("the vehicle {string} is unavailable with {int}% battery and no reading yet")
    public void theVehicleIsUnavailable(String code, int battery) throws Exception {
        var json= vehicle(code);
        assertThat((String) JsonPath.read(json, "$.state")).isEqualTo("UNAVAILABLE");
        assertThat(((Number) JsonPath.read(json, "$.batteryPercent")).intValue()).isEqualTo(battery);
        assertThat((Object) JsonPath.read(json, "$.lastReadingAt")).isNull();
    }

    @Then("the vehicle {string} is available with {int}% battery")
    public void theVehicleIsAvailable(String code, int battery) throws Exception {
        var json= vehicle(code);
        assertThat((String) JsonPath.read(json, "$.state")).isEqualTo("AVAILABLE");
        assertThat(((Number) JsonPath.read(json, "$.batteryPercent")).intValue()).isEqualTo(battery);
        assertThat((Object) JsonPath.read(json, "$.lastReadingAt")).isNotNull();
    }

    private void createClient(String name, String type, int availability, int tickets, int commission)
            throws Exception {
        var result= mvc.perform(post("/api/admin/clients").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(clientJson(name, type, availability, tickets, commission)))
                .andReturn();
        scenario.lastResult(result);
        if (result.getResponse().getStatus() == HttpStatus.CREATED.value()) {
            accountSteps.rememberClient(name, JsonPath.read(body(result), "$.id"));
        }
    }

    private void createHub(String code, String clientId, int capacity, double lat, double lon) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/admin/hubs").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"code\":\"%s\",\"clientId\":\"%s\",\"name\":\"Hub %s\","
                                + "\"location\":{\"lat\":%s,\"lon\":%s},\"capacity\":%d}")
                                .formatted(code, clientId, code, lat, lon, capacity)))
                .andReturn());
        hubLocations.put(code.toUpperCase(), new double[] {lat, lon});
    }

    private void registerVehicle(String code, String type, String model, String clientId, String hubCode)
            throws Exception {
        MockHttpServletRequestBuilder request= post("/api/admin/vehicles").with(csrf()).session(scenario.session())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"%s\",\"type\":\"%s\",\"model\":\"%s\",\"clientId\":\"%s\",\"hubCode\":\"%s\"}"
                        .formatted(code, type, model, clientId, hubCode));
        scenario.lastResult(mvc.perform(request).andReturn());
    }

    private String vehicle(String code) throws Exception {
        var result= mvc.perform(get("/api/admin/vehicles/" + code).session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(HttpStatus.OK.value());
        return body(result);
    }

    private String listClients() throws Exception {
        var result= mvc.perform(get("/api/admin/clients").session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        return body(result);
    }

    private void recordsAction(MvcResult result, String action) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        List<Map<String, Object>> changes= JsonPath.read(body(result), "$[?(@.action == '%s')]".formatted(action));
        assertThat(changes).hasSize(1);
        assertThat(changes.getFirst()).containsEntry("changedBy", accountSteps.myEmail());
        assertThat(changes.getFirst().get("changedAt")).isNotNull();
    }

    private static String clientJson(String name, String type, int availability, int tickets, int commission) {
        return ("{\"name\":\"%s\",\"type\":\"%s\",\"slaAvailabilityTargetPct\":%d,"
                + "\"slaTicketTargetPct\":%d,\"commissionPct\":%d}")
                .formatted(name, type, availability, tickets, commission);
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
