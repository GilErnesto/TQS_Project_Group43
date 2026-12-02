package pt.ua.tqs.penedomove.notification;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NotificationController {

    private final NotificationRepository notifications;

    NotificationController(NotificationRepository notifications) {
        this.notifications= notifications;
    }

    @GetMapping("/api/user/notifications")
    List<Notification> notifications(Authentication user) {
        return notifications.forUser(user.getName());
    }
}
