package pt.ua.tqs.penedomove.notification;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "User: notifications")
@RestController
class NotificationController {

    private final NotificationRepository notifications;

    NotificationController(NotificationRepository notifications) {
        this.notifications= notifications;
    }

    @Operation(summary= "List my notifications")
    @GetMapping("/api/user/notifications")
    List<Notification> notifications(Authentication user) {
        return notifications.forUser(user.getName());
    }
}
