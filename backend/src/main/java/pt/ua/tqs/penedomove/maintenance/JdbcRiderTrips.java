package pt.ua.tqs.penedomove.maintenance;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JdbcRiderTrips implements RiderTrips {

    private final JdbcClient jdbc;

    JdbcRiderTrips(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<String> vehicleOfEndedTrip(String email, String tripId) {
        return Uuids.parse(tripId).flatMap(id -> jdbc.sql("""
                        SELECT v.code FROM trip t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        JOIN account a ON a.id = t.account_id
                        WHERE t.id = :id AND t.status = 'ENDED' AND lower(a.email) = lower(:email)""")
                .param("id", id)
                .param("email", email)
                .query(String.class)
                .optional());
    }
}
