package pt.ua.tqs.penedomove.notification;

import java.time.Instant;
import java.util.List;

public interface NotificationRepository {

    void add(String accountId, String type, String message, Instant at);

    List<Notification> forUser(String email);
}
