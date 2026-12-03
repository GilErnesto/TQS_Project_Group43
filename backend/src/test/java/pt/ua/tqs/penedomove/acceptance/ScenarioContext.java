package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.spring.ScenarioScope;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * State shared by the steps of one scenario. Feature files name hubs with readable aliases ("Horta"); the data is
 * created with random codes, and this class translates between the two. A new instance is created per scenario.
 * Registered through {@link CucumberSpringConfiguration}, not by component scan, so other test contexts never see it.
 */
@ScenarioScope
public class ScenarioContext {

    public record Hub(String alias, String code, String clientId, double lat, double lon) {
    }

    /** Like the demo data: every vehicle type for tourists and residents, until a step restricts it. */
    private static final String[] EVERY_TYPE_FOR_EVERY_PROFILE= {
        "E_BIKE:TOURIST", "E_BIKE:RESIDENT", "E_SCOOTER:TOURIST", "E_SCOOTER:RESIDENT"
    };

    public record CreatedVehicle(String code, VehicleType type, Hub hub) {
    }

    private final Fixtures fixtures;
    private final Map<String, Hub> hubsByAlias= new HashMap<>();
    private final Map<String, Hub> hubsByCode= new HashMap<>();
    private final List<CreatedVehicle> vehicles= new ArrayList<>();
    private String clientId;
    private String accountId;
    private MockHttpSession session;
    private MvcResult lastResult;

    public ScenarioContext(JdbcClient jdbc) {
        this.fixtures= new Fixtures(jdbc);
    }

    public Fixtures fixtures() {
        return fixtures;
    }

    /** The scenario's default client, created on first use. */
    public String client() {
        if (clientId == null) {
            clientId= newClient();
        }
        return clientId;
    }

    /** A new client with a current rule set that lets tourists and residents use every vehicle type. */
    public String newClient() {
        var id= fixtures.client("Acceptance Org " + UUID.randomUUID());
        fixtures.permissions(id, EVERY_TYPE_FOR_EVERY_PROFILE);
        return id;
    }

    public void addHub(Hub hub) {
        assertThat(hubsByAlias).as("hub alias already used in this scenario").doesNotContainKey(hub.alias());
        hubsByAlias.put(hub.alias(), hub);
        hubsByCode.put(hub.code(), hub);
    }

    public Hub hub(String alias) {
        assertThat(hubsByAlias).as("hub declared in this scenario").containsKey(alias);
        return hubsByAlias.get(alias);
    }

    /** The hub created in this scenario with the given code, or empty for hubs from demo data or other tests. */
    public Optional<Hub> hubWithCode(String code) {
        return Optional.ofNullable(hubsByCode.get(code));
    }

    public void addVehicle(CreatedVehicle vehicle) {
        vehicles.add(vehicle);
    }

    public CreatedVehicle onlyVehicle(VehicleType type, String hubAlias) {
        var matching= vehicles.stream()
                .filter(v -> v.type() == type && v.hub().alias().equals(hubAlias))
                .toList();
        assertThat(matching).as("vehicles of type %s at %s", type, hubAlias).hasSize(1);
        return matching.getFirst();
    }

    public MockHttpSession session() {
        assertThat(session).as("a logged in user; add 'Given I am logged in as a user'").isNotNull();
        return session;
    }

    public void session(MockHttpSession session) {
        this.session= session;
    }

    public String accountId() {
        assertThat(accountId).as("a logged in user; add 'Given I am logged in as a user'").isNotNull();
        return accountId;
    }

    public void accountId(String accountId) {
        this.accountId= accountId;
    }

    public MvcResult lastResult() {
        assertThat(lastResult).as("a request made in a When step").isNotNull();
        return lastResult;
    }

    public void lastResult(MvcResult result) {
        this.lastResult= result;
    }
}
