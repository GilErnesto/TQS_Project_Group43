package pt.ua.tqs.penedomove.acceptance;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.cucumber.java.en.Given;
import java.time.Instant;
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
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps shared by many features: the logged in user, hubs, vehicles and telemetry.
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
        var email= "user-" + UUID.randomUUID() + "@acceptance.test";
        accounts.add(new Account(UUID.randomUUID().toString(), "Acceptance User", email, encoder.encode(PASSWORD),
                Role.USER, null, AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        scenario.session((MockHttpSession) result.getRequest().getSession(false));
    }

    @Given("a hub {string} at {double}, {double}")
    public void aHubAt(String alias, double lat, double lon) {
        var code= scenario.fixtures().hub(scenario.client(), HUB_CAPACITY, lat, lon);
        scenario.addHub(new ScenarioContext.Hub(alias, code, lat, lon));
    }

    @Given("a(n) {vehicleState} {vehicleType} with {int}% battery at {string}")
    public void aVehicleWithBatteryAt(VehicleState state, VehicleType type, int battery, String hubAlias) {
        var hub= scenario.hub(hubAlias);
        var code= scenario.fixtures().vehicle(scenario.client(), hub.code(), type.name(), state.name());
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
}
