package pt.ua.tqs.penedomove.route;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JdbcDurationLimits implements DurationLimits {

    private final JdbcClient jdbc;

    JdbcDurationLimits(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<Integer> maximumMinutes(String clientId) {
        return Uuids.parse(clientId)
                .flatMap(id -> jdbc.sql("""
                                SELECT max_duration_min FROM rule_set
                                WHERE client_id = :client AND valid_to IS NULL""")
                        .param("client", id)
                        .query(Integer.class)
                        .optional());
    }
}
