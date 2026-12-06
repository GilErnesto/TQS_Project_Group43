package pt.ua.tqs.penedomove.notification;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcNotificationRepository implements NotificationRepository {

    private final JdbcClient jdbc;

    JdbcNotificationRepository(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public void add(String accountId, String type, String message, Instant at) {
        jdbc.sql("""
                        INSERT INTO notification (id, account_id, type, message, created_at)
                        VALUES (:id, :account, :type, :message, :at)""")
                .param("id", UUID.randomUUID())
                .param("account", UUID.fromString(accountId))
                .param("type", type)
                .param("message", message)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<Notification> forUser(String email) {
        return jdbc.sql("""
                        SELECT n.id, n.type, n.message, n.created_at, n.read_at
                        FROM notification n
                        JOIN account a ON a.id = n.account_id
                        WHERE a.email = :email
                        ORDER BY n.created_at DESC""")
                .param("email", email)
                .query((rs, row) -> {
                    var readAt= rs.getObject("read_at", OffsetDateTime.class);
                    return new Notification(
                            rs.getString("id"),
                            rs.getString("type"),
                            rs.getString("message"),
                            rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                            readAt == null ? null : readAt.toInstant());
                })
                .list();
    }
}
