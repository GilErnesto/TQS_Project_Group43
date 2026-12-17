package pt.ua.tqs.penedomove.telemetry;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JdbcTelemetryStore implements TelemetryStore {

    private static final int BATCH= 10_000;

    private final JdbcClient jdbc;
    private final Counter readings;

    JdbcTelemetryStore(JdbcClient jdbc, MeterRegistry registry) {
        this.jdbc= jdbc;
        this.readings= Counter.builder("penedomove.telemetry.readings").description("Telemetry readings stored").register(registry);
    }

    @Override
    public void save(TelemetryReading reading) {
        var stored= jdbc.sql("""
                INSERT INTO telemetry_reading
                    (vehicle_id, read_at, received_at, battery_percent, position, locked, fault_code, trip_id)
                SELECT v.id, ?, now(), ?, ST_SetSRID(ST_MakePoint(?, ?), 4326), ?, ?,
                       (SELECT t.id FROM trip t WHERE t.vehicle_id = v.id AND t.status = 'ACTIVE')
                FROM vehicle v WHERE v.code = ?""")
                .params(Timestamp.from(reading.timestamp()), reading.batteryPercent(), reading.lon(), reading.lat(),
                        reading.locked(), reading.faultCode(), reading.vehicleId())
                .update();
        if (stored > 0) {
            readings.increment();
        }
    }

    @Override
    public void unlinkTrip(String tripId) {
        Uuids.parse(tripId).ifPresent(trip -> jdbc.sql("UPDATE telemetry_reading SET trip_id = NULL WHERE trip_id = ?")
                .param(trip).update());
    }

    @Override
    public int deleteOlderThan(Instant cutoff) {
        var total= 0;
        int removed;
        do {
            removed= jdbc.sql("""
                    DELETE FROM telemetry_reading
                    WHERE id IN (SELECT id FROM telemetry_reading WHERE read_at < ? LIMIT ?)""")
                    .params(Timestamp.from(cutoff), BATCH)
                    .update();
            total+= removed;
        } while (removed == BATCH);
        return total;
    }
}
