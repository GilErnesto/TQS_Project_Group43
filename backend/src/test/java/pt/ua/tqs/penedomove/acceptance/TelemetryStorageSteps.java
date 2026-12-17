package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import org.springframework.jdbc.core.simple.JdbcClient;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public class TelemetryStorageSteps {

    private final ScenarioContext scenario;
    private final JdbcClient jdbc;

    public TelemetryStorageSteps(ScenarioContext scenario, JdbcClient jdbc) {
        this.scenario= scenario;
        this.jdbc= jdbc;
    }

    @Then("{int} telemetry reading(s) of the {vehicleType} at {string} are linked to a trip")
    public void readingsAreLinkedToATrip(int count, VehicleType type, String hubAlias) {
        assertThat(linkedReadings(type, hubAlias)).isEqualTo(count);
    }

    @Then("no telemetry reading of the {vehicleType} at {string} is linked to a trip")
    public void noReadingIsLinkedToATrip(VehicleType type, String hubAlias) {
        assertThat(linkedReadings(type, hubAlias)).isZero();
    }

    private long linkedReadings(VehicleType type, String hubAlias) {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        return jdbc.sql("""
                SELECT count(*) FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id
                WHERE v.code = ? AND r.trip_id IS NOT NULL""")
                .params(code).query(Long.class).single();
    }

    @Then("the {vehicleType} at {string} stays at the hub {string}")
    public void theVehicleStaysAtTheHub(VehicleType type, String hubAlias, String expectedAlias) {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        var current= jdbc.sql("SELECT h.code FROM vehicle v JOIN hub h ON h.id = v.hub_id WHERE v.code = ?")
                .params(code).query(String.class).single();
        assertThat(current).isEqualTo(scenario.hub(expectedAlias).code());
    }

    @Then("the telemetry history of the {vehicleType} at {string} has {int} reading(s)")
    public void theHistoryHasReadings(VehicleType type, String hubAlias, int count) {
        var code= scenario.onlyVehicle(type, hubAlias).code();
        var stored= jdbc.sql("SELECT count(*) FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id WHERE v.code = ?")
                .params(code).query(Long.class).single();
        assertThat(stored).isEqualTo(count);
    }
}
