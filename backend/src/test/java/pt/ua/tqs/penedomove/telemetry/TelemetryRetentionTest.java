package pt.ua.tqs.penedomove.telemetry;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TelemetryRetentionTest {

    @Test
    void purgeDeletesEverythingOlderThanTheRetention() {
        // Testa: a tarefa de purga apaga as leituras mais antigas que o período de retenção.
        // Como: relógio fixo em 2026-12-01 10:00 UTC, retenção de 30 dias e um armazém simulado.
        // Espera: o armazém é chamado com o limite 2026-11-01 10:00 UTC.
        var store= mock(TelemetryStore.class);
        var clock= Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

        new TelemetryRetention(store, clock, Duration.ofDays(30)).purge();

        verify(store).deleteOlderThan(Instant.parse("2026-11-01T10:00:00Z"));
    }
}
