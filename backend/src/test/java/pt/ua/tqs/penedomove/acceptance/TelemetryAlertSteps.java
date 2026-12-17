package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.After;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public class TelemetryAlertSteps {

    private static final String STATE_LOGGER= "pt.ua.tqs.penedomove.vehicle.VehicleStateService";

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final TelemetryHandler telemetry;
    private ListAppender<ILoggingEvent> logs;
    private String unknownCode;

    public TelemetryAlertSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, TelemetryHandler telemetry) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.telemetry= telemetry;
    }

    @After
    public void stopListening() {
        if (logs != null) {
            ((Logger) LoggerFactory.getLogger(STATE_LOGGER)).detachAppender(logs);
        }
    }

    @When("a reading arrives from a vehicle that does not exist")
    public void aReadingArrivesFromAnUnknownVehicle() {
        logs= new ListAppender<>();
        logs.start();
        ((Logger) LoggerFactory.getLogger(STATE_LOGGER)).addAppender(logs);
        unknownCode= "NOPE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        telemetry.handle(new TelemetryReading(unknownCode, Instant.now(), 50, 38.5, -28.6, null, true, null));
    }

    @Then("the reading is rejected and logged")
    public void theReadingIsRejectedAndLogged() {
        var vehicles= jdbc.sql("SELECT count(*) FROM vehicle WHERE code = ?").params(unknownCode)
                .query(Long.class).single();
        assertThat(vehicles).as("vehicles created by the reading").isZero();
        assertThat(logs.list)
                .anySatisfy(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.WARN);
                    assertThat(event.getFormattedMessage()).contains(unknownCode);
                });
    }

    @Then("the open alerts show the {vehicleType} at {string} with the fault {string} and the time of the reading")
    public void theAlertsShowTheVehicle(VehicleType type, String hubAlias, String faultCode) throws Exception {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        List<Map<String, Object>> alerts= alertsOf(vehicle.code());
        assertThat(alerts).hasSize(1);
        var alert= alerts.getFirst();
        assertThat(alert).containsEntry("hubId", vehicle.hub().code()).containsEntry("faultCode", faultCode);
        var readingAt= Instant.parse((String) alert.get("readingAt"));
        assertThat(Duration.between(readingAt, Instant.now()).abs()).isLessThan(Duration.ofMinutes(1));
    }

    @Then("the technician sees {int} open alert(s) for the {vehicleType} at {string}")
    public void theTechnicianSeesAlerts(int count, VehicleType type, String hubAlias) throws Exception {
        assertThat(alertsOf(scenario.onlyVehicle(type, hubAlias).code())).hasSize(count);
    }

    private List<Map<String, Object>> alertsOf(String vehicleCode) throws Exception {
        var result= mvc.perform(get("/api/technician/alerts").session(scenario.session())).andReturn();
        assertThat(result.getResponse().getStatus()).as("listing the alerts").isEqualTo(200);
        return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8),
                "$[?(@.vehicleId == '%s')]".formatted(vehicleCode));
    }
}
