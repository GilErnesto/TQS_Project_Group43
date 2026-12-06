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
        // Testa: que o parser lê cada campo de uma leitura válida com o valor correto.
        // Como: faz parse de TelemetrySamples.VALID e compara veículo, timestamp, bateria, coordenadas, hub, bloqueio e falha.
        // Espera: EB-001, 2026-11-22T18:00Z, bateria 87, lat 40.64, lon -8.65, HUB-01, bloqueado e sem código de falha.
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
        // Testa: que um campo fault preenchido é lido como o código da falha.
        // Como: troca "fault":null por um fault com código BRAKE no payload válido e faz parse.
        // Espera: faultCode() devolve "BRAKE".
        var json= TelemetrySamples.VALID.replace("\"fault\":null", "\"fault\":{\"code\":\"BRAKE\"}");

        assertThat(parser.parse(json).faultCode()).isEqualTo("BRAKE");
    }

    @Test
    void parsesAVehicleInUseWithoutHub() {
        // Testa: que um veículo em uso, sem hub e desbloqueado, é aceite e lido com hub nulo.
        // Como: substitui hubId por null e locked por false no payload válido e faz parse.
        // Espera: hubId() é null e locked() é false.
        var json= TelemetrySamples.VALID.replace("\"hubId\":\"HUB-01\"", "\"hubId\":null").replace("\"locked\":true", "\"locked\":false");

        var reading= parser.parse(json);

        assertThat(reading.hubId()).isNull();
        assertThat(reading.locked()).isFalse();
    }

    @ParameterizedTest
    @MethodSource("invalidPayloads")
    void rejectsPayloadsOutsideTheContract(String json) {
        // Testa: que o parser rejeita todos os payloads que estão fora do contrato.
        // Como: repete para cada payload de TelemetrySamples.invalid() e faz parse.
        // Espera: cada payload lança InvalidTelemetryException.
        assertThatThrownBy(() -> parser.parse(json)).isInstanceOf(InvalidTelemetryException.class);
    }

    @Test
    void rejectsAnUnparseableTimestamp() {
        // Testa: que um timestamp que não é ISO-8601 é rejeitado pelo parser.
        // Como: substitui 2026-11-22T18:00:00Z por "yesterday" no payload válido e faz parse.
        // Espera: lança InvalidTelemetryException.
        var json= TelemetrySamples.VALID.replace("2026-11-22T18:00:00Z", "yesterday");

        assertThatThrownBy(() -> parser.parse(json)).isInstanceOf(InvalidTelemetryException.class);
    }

    static Stream<String> invalidPayloads() {
        return TelemetrySamples.invalid().stream();
    }
}
