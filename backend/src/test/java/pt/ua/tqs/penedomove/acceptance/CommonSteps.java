package pt.ua.tqs.penedomove.acceptance;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps shared by many features: the logged in user, hubs and their clients' permissions, vehicles and telemetry.
 * Every hub belongs to a client that lets tourists and residents use every vehicle type, until a step restricts it.
 */
public class CommonSteps {

    private static final String PASSWORD= "correct-horse";
    private static final int HUB_CAPACITY= 20;

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final TelemetryHandler telemetry;

    public CommonSteps(ScenarioContext scenario, MockMvc mvc, AccountRepository accounts, PasswordEncoder encoder,
            TelemetryHandler telemetry) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.accounts= accounts;
        this.encoder= encoder;
        this.telemetry= telemetry;
    }

    @Given("I am logged in as a user")
    public void iAmLoggedInAsAUser() throws Exception {
        logIn(Role.USER);
    }

    @Given("I am logged in as a technician")
    public void iAmLoggedInAsATechnician() throws Exception {
        logIn(Role.TECHNICIAN);
    }

    @Given("I am logged in as an admin")
    public void iAmLoggedInAsAnAdmin() throws Exception {
        logIn(Role.ADMIN);
    }

    private void logIn(Role role) throws Exception {
        var email= role.name().toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + "@acceptance.test";
        var accountId= UUID.randomUUID().toString();
        accounts.add(new Account(accountId, "Acceptance " + role, email, encoder.encode(PASSWORD),
                role, null, AccountStatus.ACTIVE));
        scenario.accountId(accountId);
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        scenario.session((MockHttpSession) result.getRequest().getSession(false));
    }

    @Given("a hub {string} at {double}, {double}")
    public void aHubAt(String alias, double lat, double lon) {
        addHub(alias, scenario.client(), lat, lon);
    }

    @Given("a hub {string} of another client at {double}, {double}")
    public void aHubOfAnotherClientAt(String alias, double lat, double lon) {
        addHub(alias, scenario.newClient(), lat, lon);
    }

    @Given("a full hub {string} at {double}, {double}")
    public void aFullHubAt(String alias, double lat, double lon) {
        var clientId= scenario.client();
        var code= scenario.fixtures().hub(clientId, 1, lat, lon);
        scenario.fixtures().vehicle(clientId, code, "E_BIKE", "AVAILABLE");
        scenario.addHub(new ScenarioContext.Hub(alias, code, clientId, lat, lon));
    }

    @Given("the client of {string} lets {userProfile}s use only {vehicleType}s")
    public void theClientOfLetsAProfileUseOnly(String hubAlias, UserProfile profile, VehicleType type) {
        scenario.fixtures().onlyPermit(scenario.hub(hubAlias).clientId(), profile.name(), type.name());
    }

    @Given("a(n) {vehicleState} {vehicleType} with {int}% battery at {string}")
    public void aVehicleWithBatteryAt(VehicleState state, VehicleType type, int battery, String hubAlias) {
        var hub= scenario.hub(hubAlias);
        var code= scenario.fixtures().vehicle(hub.clientId(), hub.code(), type.name(), state.name());
        scenario.fixtures().battery(code, battery);
        scenario.addVehicle(new ScenarioContext.CreatedVehicle(code, type, hub));
    }

    @Given("the {vehicleType} at {string} reports {int}% battery")
    public void theVehicleAtReportsBattery(VehicleType type, String hubAlias, int battery) {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var hub= vehicle.hub();
        telemetry.handle(new TelemetryReading(
                vehicle.code(), Instant.now(), battery, hub.lat(), hub.lon(), hub.code(), true, null));
    }

    @When("the {vehicleType} at {string} reports a position at the hub {string}")
    public void theVehicleAtReportsAPositionAtTheHub(VehicleType type, String hubAlias, String reportedAlias) {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var reported= scenario.hub(reportedAlias);
        telemetry.handle(new TelemetryReading(
                vehicle.code(), Instant.now(), 80, reported.lat(), reported.lon(), reported.code(), false, null));
    }

    @Given("the {vehicleType} at {string} reports the fault {string}")
    public void theVehicleAtReportsTheFault(VehicleType type, String hubAlias, String faultCode) {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var hub= vehicle.hub();
        telemetry.handle(new TelemetryReading(
                vehicle.code(), Instant.now(), 90, hub.lat(), hub.lon(), hub.code(), true, faultCode));
    }

    private void addHub(String alias, String clientId, double lat, double lon) {
        var code= scenario.fixtures().hub(clientId, HUB_CAPACITY, lat, lon);
        scenario.addHub(new ScenarioContext.Hub(alias, code, clientId, lat, lon));
    }
}
