package pt.ua.tqs.penedomove.telemetry;

import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name= "penedomove.telemetry.purge.enabled", havingValue= "true", matchIfMissing= true)
class TelemetryRetention {

    private final TelemetryStore store;
    private final Clock clock;
    private final Duration retention;

    TelemetryRetention(
            TelemetryStore store, Clock clock, @Value("${penedomove.telemetry.retention:30d}") Duration retention) {
        this.store= store;
        this.clock= clock;
        this.retention= retention;
    }

    @Scheduled(fixedDelayString= "${penedomove.telemetry.purge-every-ms:3600000}")
    void purge() {
        store.deleteOlderThan(clock.instant().minus(retention));
    }
}
