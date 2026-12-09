package pt.ua.tqs.penedomove.client;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Rule sets are versioned: changing the rules closes the current one and adds a new one, so bookings and trips that
 * keep the old one's id are still charged by it (BR16).
 */
@Repository
class JdbcRuleSetRepository implements RuleSetRepository {

    private final JdbcClient jdbc;

    JdbcRuleSetRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<ClientRules> current(String clientId) {
        return jdbc.sql("""
                        SELECT id, valid_from, max_duration_min, overtime_rate_per_min, no_show_fee
                        FROM rule_set WHERE client_id = :client AND valid_to IS NULL""")
                .param("client", UUID.fromString(clientId))
                .query((rs, row) -> new ClientRules(
                        rs.getObject("valid_from", OffsetDateTime.class).toInstant(),
                        rs.getInt("max_duration_min"),
                        rs.getBigDecimal("overtime_rate_per_min"),
                        rs.getBigDecimal("no_show_fee"),
                        rates(rs.getObject("id", UUID.class))))
                .optional();
    }

    /** The permitted types and profiles with their tariff; a permission without a tariff is shown as free. */
    private List<ClientRules.Rate> rates(UUID ruleSet) {
        return jdbc.sql("""
                        SELECT p.vehicle_type, p.user_profile, coalesce(t.price_per_min, 0) AS price
                        FROM vehicle_permission p
                        LEFT JOIN tariff t ON t.rule_set_id = p.rule_set_id AND t.vehicle_type = p.vehicle_type
                                          AND t.user_profile = p.user_profile
                        WHERE p.rule_set_id = :rules
                        ORDER BY p.vehicle_type, p.user_profile""")
                .param("rules", ruleSet)
                .query((rs, row) -> new ClientRules.Rate(
                        VehicleType.valueOf(rs.getString("vehicle_type")),
                        UserProfile.valueOf(rs.getString("user_profile")),
                        rs.getBigDecimal("price")))
                .list();
    }

    @Override
    public Optional<String> lockCurrent(String clientId) {
        return jdbc.sql("SELECT id FROM rule_set WHERE client_id = :client AND valid_to IS NULL FOR UPDATE")
                .param("client", UUID.fromString(clientId))
                .query(String.class)
                .optional();
    }

    @Override
    public void close(String ruleSetId, Instant at) {
        jdbc.sql("UPDATE rule_set SET valid_to = :at WHERE id = :id")
                .param("at", Timestamp.from(at))
                .param("id", UUID.fromString(ruleSetId))
                .update();
    }

    @Override
    public void add(String clientId, ClientRules rules, String createdBy) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO rule_set (id, client_id, max_duration_min, overtime_rate_per_min, no_show_fee,
                                              valid_from, created_by)
                        VALUES (:id, :client, :max, :overtime, :noShow, :from, :by)""")
                .param("id", id)
                .param("client", UUID.fromString(clientId))
                .param("max", rules.maxDurationMinutes())
                .param("overtime", rules.overtimeRatePerMinute())
                .param("noShow", rules.noShowFee())
                .param("from", Timestamp.from(rules.validFrom()))
                .param("by", UUID.fromString(createdBy))
                .update();
        for (var rate : rules.rates()) {
            jdbc.sql("INSERT INTO vehicle_permission (rule_set_id, vehicle_type, user_profile) VALUES (:rules, :type, :profile)")
                    .param("rules", id)
                    .param("type", rate.vehicleType().name())
                    .param("profile", rate.userProfile().name())
                    .update();
            jdbc.sql("""
                            INSERT INTO tariff (rule_set_id, vehicle_type, user_profile, price_per_min)
                            VALUES (:rules, :type, :profile, :price)""")
                    .param("rules", id)
                    .param("type", rate.vehicleType().name())
                    .param("profile", rate.userProfile().name())
                    .param("price", rate.pricePerMinute())
                    .update();
        }
    }
}
