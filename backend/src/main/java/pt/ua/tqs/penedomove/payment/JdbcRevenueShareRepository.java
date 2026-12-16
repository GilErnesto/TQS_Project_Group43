package pt.ua.tqs.penedomove.payment;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRevenueShareRepository implements RevenueShareRepository {

    private final JdbcClient jdbc;

    JdbcRevenueShareRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    /** The commission is rounded to the cent, half up, and the client gets the rest: the two always add up. */
    @Override
    public void record(String chargeId, Instant at) {
        jdbc.sql("""
                        INSERT INTO revenue_share (charge_id, client_id, gross, commission_pct, commission_amount,
                                                   client_net, recorded_at)
                        SELECT ch.id, c.id, ch.amount, c.commission_pct,
                               round(ch.amount * c.commission_pct / 100, 2),
                               ch.amount - round(ch.amount * c.commission_pct / 100, 2),
                               :at
                        FROM charge ch
                        LEFT JOIN trip t ON t.id = ch.trip_id
                        LEFT JOIN booking b ON b.id = ch.booking_id
                        JOIN vehicle v ON v.id = coalesce(t.vehicle_id, b.vehicle_id)
                        JOIN client c ON c.id = v.client_id
                        WHERE ch.id = :charge AND ch.status = 'PAID' AND ch.kind IN ('TRIP', 'NO_SHOW')
                        ON CONFLICT (charge_id) DO NOTHING""")
                .param("charge", UUID.fromString(chargeId))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void reverse(String chargeId, Instant at) {
        jdbc.sql("UPDATE revenue_share SET reversed_at = :at WHERE charge_id = :charge AND reversed_at IS NULL")
                .param("charge", UUID.fromString(chargeId))
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }
}
