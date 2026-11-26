package pt.ua.tqs.penedomove.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class TelemetryParserTest {

    private final TelemetryParser parser= new TelemetryParser();

    @Test
    void parsesEveryFieldOfAValidReading() {
        var reading= parser.parse(TelemetrySamples.VALID);

        assertThat(reading.vehicleId()).isEqualTo("EB-001");
        assertThat(reading.timestamp()).isEqualTo(Instant.parse("2026-11-22T18:00:00Z"));
        assertThat(reading.batteryPercent()).isEqualTo(87);
        assertThat(reading.lat()).isEqualTo(40.64);
        assertThat(reading.lon()).isEqualTo(-8.65);
        assertThat(reading.hubId()).isEqualTo("HUB-01");
        assertThat(reading.locked()).isTrue();
        assertThat(reading.faultCode()).isNull();
    }

    @Test
    void parsesAFaultCode() {
        var json= TelemetrySamples.VALID.replace("\"fault\":null", "\"fault\":{\"code\":\"BRAKE\"}");

        assertThat(parser.parse(json).faultCode()).isEqualTo("BRAKE");
    }

    @Test
    void parsesAVehicleInUseWithoutHub() {
        var json= TelemetrySamples.VALID.replace("\"hubId\":\"HUB-01\"", "\"hubId\":null").replace("\"locked\":true", "\"locked\":false");

        var reading= parser.parse(json);

        assertThat(reading.hubId()).isNull();
        assertThat(reading.locked()).isFalse();
    }

    @ParameterizedTest
    @MethodSource("invalidPayloads")
    void rejectsPayloadsOutsideTheContract(String json) {
        assertThatThrownBy(() -> parser.parse(json)).isInstanceOf(InvalidTelemetryException.class);
    }

    @Test
    void rejectsAnUnparseableTimestamp() {
        var json= TelemetrySamples.VALID.replace("2026-11-22T18:00:00Z", "yesterday");

        assertThatThrownBy(() -> parser.parse(json)).isInstanceOf(InvalidTelemetryException.class);
    }

    static Stream<String> invalidPayloads() {
        return TelemetrySamples.invalid().stream();
    }
}
