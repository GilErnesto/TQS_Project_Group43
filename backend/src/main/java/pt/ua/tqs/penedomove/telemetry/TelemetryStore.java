package pt.ua.tqs.penedomove.telemetry;

import java.time.Instant;

public interface TelemetryStore {

    void save(TelemetryReading reading);

    int deleteOlderThan(Instant cutoff);

    void unlinkTrip(String tripId);
}
