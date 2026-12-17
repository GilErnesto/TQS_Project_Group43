package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public class ZoneAlertSteps {

    private static final String PASSWORD= "correct-horse";

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final TelemetryHandler telemetry;
    private final AccountSteps accountSteps;

    public ZoneAlertSteps(ScenarioContext scenario, MockMvc mvc, AccountRepository accounts, PasswordEncoder encoder,
            TelemetryHandler telemetry, AccountSteps accountSteps) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.accounts= accounts;
        this.encoder= encoder;
        this.telemetry= telemetry;
        this.accountSteps= accountSteps;
    }

    @Given("{string} is riding the {vehicleType} at {string}")
    public void isRiding(String email, VehicleType type, String hubAlias) {
        var accountId= UUID.randomUUID().toString();
        accounts.add(new Account(accountId, "Ana", email, encoder.encode(PASSWORD), Role.USER, null,
                AccountStatus.ACTIVE));
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        scenario.fixtures().startTrip(vehicle.code(), vehicle.hub().code(), accountId);
    }

    @When("the {vehicleType} at {string} reports the position {double}, {double}")
    public void reportsThePosition(VehicleType type, String hubAlias, double lat, double lon) {
        telemetry.handle(new TelemetryReading(scenario.onlyVehicle(type, hubAlias).code(), Instant.now(), 80, lat,
                lon, null, false, null));
    }

    @When("I close the zone exit alert of the {vehicleType} at {string}")
    public void iCloseTheAlert(VehicleType type, String hubAlias) throws Exception {
        var alert= alertsOf("OPEN", scenario.onlyVehicle(type, hubAlias).code());
        assertThat(alert).as("an open alert to close").hasSize(1);
        scenario.lastResult(mvc.perform(post("/api/admin/zone-alerts/%s/close".formatted(alert.getFirst().get("id")))
                        .with(csrf()).session(scenario.session()))
                .andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @When("I open the open zone exit alerts")
    public void iOpenTheAlerts() throws Exception {
        scenario.lastResult(mvc.perform(get("/api/admin/zone-alerts").session(scenario.session())).andReturn());
    }

    @When("I create the zone {string} for the client of {string} covering {double}, {double} to {double}, {double}")
    public void iCreateTheZone(String name, String hubAlias, double minLon, double minLat, double maxLon,
            double maxLat) throws Exception {
        var ring= "[[%s,%s],[%s,%s],[%s,%s],[%s,%s],[%s,%s]]".formatted(minLon, minLat, maxLon, minLat, maxLon,
                maxLat, minLon, maxLat, minLon, minLat);
        createZone(name, scenario.hub(hubAlias).clientId(), "{\"type\":\"Polygon\",\"coordinates\":[" + ring + "]}");
    }

    @When("I create a zone {string} for the client of {string} with an area that is not a polygon")
    public void iCreateAZoneWithABadArea(String name, String hubAlias) throws Exception {
        createZone(name, scenario.hub(hubAlias).clientId(), "{\"type\":\"Point\",\"coordinates\":[-7.6,41.5]}");
    }

    @When("I remove the zone {string} of the client of {string}")
    public void iRemoveTheZone(String name, String hubAlias) throws Exception {
        var id= zoneId(name, scenario.hub(hubAlias).clientId());
        scenario.lastResult(mvc.perform(delete("/api/admin/zones/" + id).with(csrf()).session(scenario.session()))
                .andReturn());
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
    }

    @Then("an open zone exit alert shows the {vehicleType} at {string}, the user {string} and the position {double}, {double}")
    public void anOpenAlertShows(VehicleType type, String hubAlias, String email, double lat, double lon)
            throws Exception {
        var alerts= alertsOf("OPEN", scenario.onlyVehicle(type, hubAlias).code());
        assertThat(alerts).hasSize(1);
        var alert= alerts.getFirst();
        assertThat(alert).containsEntry("userEmail", email).containsEntry("zoneName", "Zona Norte");
        assertThat(alert.get("readingAt")).isNotNull();
        var position= (Map<String, Object>) alert.get("position");
        assertThat(((Number) position.get("lat")).doubleValue()).isEqualTo(lat);
        assertThat(((Number) position.get("lon")).doubleValue()).isEqualTo(lon);
    }

    @Then("the alert of the {vehicleType} at {string} was raised less than 10 seconds after the reading")
    public void theAlertWasRaisedQuickly(VehicleType type, String hubAlias) throws Exception {
        var alert= alertsOf("OPEN", scenario.onlyVehicle(type, hubAlias).code()).getFirst();
        var readingAt= Instant.parse((String) alert.get("readingAt"));
        var raisedAt= Instant.parse((String) alert.get("raisedAt"));
        assertThat(Duration.between(readingAt, raisedAt).abs()).isLessThan(Duration.ofSeconds(10));
    }

    @Then("no zone exit alert exists for the {vehicleType} at {string}")
    public void noAlertExists(VehicleType type, String hubAlias) throws Exception {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        assertThat(alertsOf("OPEN", code)).isEmpty();
        assertThat(alertsOf("CLOSED", code)).isEmpty();
    }

    @Then("there is/are {int} open zone exit alert(s) for the {vehicleType} at {string}")
    public void thereAreOpenAlerts(int count, VehicleType type, String hubAlias) throws Exception {
        assertThat(alertsOf("OPEN", scenario.onlyVehicle(type, hubAlias).code())).hasSize(count);
    }

    @Then("the zone exit alert of the {vehicleType} at {string} is closed with the reason {word}")
    public void theAlertIsClosed(VehicleType type, String hubAlias, String reason) throws Exception {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        assertThat(alertsOf("OPEN", code)).isEmpty();
        var closed= alertsOf("CLOSED", code);
        assertThat(closed).hasSize(1);
        assertThat(closed.getFirst()).containsEntry("closeReason", reason);
        assertThat(closed.getFirst().get("closedAt")).isNotNull();
        if ("ADMIN".equals(reason)) {
            assertThat(closed.getFirst()).containsEntry("closedBy", accountSteps.myEmail());
        }
    }

    @Then("{string} is warned in the app about the {vehicleType} at {string}")
    public void isWarnedInTheApp(String email, VehicleType type, String hubAlias) throws Exception {
        var login= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD))).andReturn();
        assertThat(login.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        var result= mvc.perform(get("/api/user/notifications")
                .session((MockHttpSession) login.getRequest().getSession(false))).andReturn();
        List<Map<String, Object>> zoneExits= JsonPath.read(body(result), "$[?(@.type == 'ZONE_EXIT')]");
        assertThat(zoneExits).hasSize(1);
        assertThat((String) zoneExits.getFirst().get("message")).contains(scenario.onlyVehicle(type, hubAlias).code());
    }

    @Then("the zones of the client of {string} include {string}")
    public void theZonesInclude(String hubAlias, String name) throws Exception {
        assertThat(zoneNames(scenario.hub(hubAlias).clientId())).contains(name);
    }

    @Then("the zones of the client of {string} do not include {string}")
    public void theZonesDoNotInclude(String hubAlias, String name) throws Exception {
        assertThat(zoneNames(scenario.hub(hubAlias).clientId())).doesNotContain(name);
    }

    private List<Map<String, Object>> alertsOf(String status, String vehicleCode) throws Exception {
        var result= mvc.perform(get("/api/admin/zone-alerts").param("status", status).session(scenario.session()))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        return JsonPath.read(body(result), "$[?(@.vehicleCode == '%s')]".formatted(vehicleCode));
    }

    private void createZone(String name, String clientId, String area) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/admin/zones").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"%s\",\"name\":\"%s\",\"area\":%s}".formatted(clientId, name, area)))
                .andReturn());
    }

    private List<String> zoneNames(String clientId) throws Exception {
        var result= mvc.perform(get("/api/admin/zones").param("clientId", clientId).session(scenario.session()))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
        return JsonPath.read(body(result), "$[*].name");
    }

    private String zoneId(String name, String clientId) throws Exception {
        var result= mvc.perform(get("/api/admin/zones").param("clientId", clientId).session(scenario.session()))
                .andReturn();
        List<String> ids= JsonPath.read(body(result), "$[?(@.name == '%s')].id".formatted(name));
        assertThat(ids).hasSize(1);
        return ids.getFirst();
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
