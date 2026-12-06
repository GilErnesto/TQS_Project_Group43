package pt.ua.tqs.penedomove.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcNotificationRepositoryIT {

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void userSeesOnlyTheirNotificationsNewestFirst() {
        // Testa: que cada utilizador vê só as suas notificações, as mais recentes primeiro.
        // Como: guarda duas notificações do utilizador (10:00 e 11:00) e uma de outro, e consulta por email.
        // Espera: lista com "second" e depois "first", tipo ZONE_EXIT, hora 11:00 e readAt nulo.
        var fixtures= new Fixtures(jdbc);
        var user= fixtures.user();
        var other= fixtures.user();
        notifications.add(user, "ZONE_EXIT", "first", Instant.parse("2026-12-01T10:00:00Z"));
        notifications.add(user, "ZONE_EXIT", "second", Instant.parse("2026-12-01T11:00:00Z"));
        notifications.add(other, "ZONE_EXIT", "not yours", Instant.parse("2026-12-01T12:00:00Z"));

        assertThat(notifications.forUser(user + "@rider.test"))
                .extracting(Notification::message)
                .containsExactly("second", "first");
        assertThat(notifications.forUser(user + "@rider.test").getFirst()).satisfies(notification -> {
            assertThat(notification.type()).isEqualTo("ZONE_EXIT");
            assertThat(notification.createdAt()).isEqualTo(Instant.parse("2026-12-01T11:00:00Z"));
            assertThat(notification.readAt()).isNull();
        });
    }
}
