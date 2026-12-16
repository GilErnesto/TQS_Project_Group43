package pt.ua.tqs.penedomove.maintenance;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRiderTrips implements RiderTrips {

    private final JdbcClient jdbc;

    JdbcRiderTrips(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<String> vehicleOfActiveTrip(String email) {
        return jdbc.sql("""
                        SELECT v.code FROM trip t
                        JOIN vehicle v ON v.id = t.vehicle_id
                        JOIN account a ON a.id = t.account_id
                        WHERE t.status = 'ACTIVE' AND lower(a.email) = lower(:email)""")
                .param("email", email)
                .query(String.class)
                .optional();
    }

    @Override
    public boolean vehicleInTrip(String vehicleCode) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM trip t JOIN vehicle v ON v.id = t.vehicle_id
                                       WHERE t.status = 'ACTIVE' AND v.code = :code)""")
                .param("code", vehicleCode)
                .query(Boolean.class)
                .single();
    }
}
