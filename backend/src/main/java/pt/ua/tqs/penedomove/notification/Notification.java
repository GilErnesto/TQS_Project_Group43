package pt.ua.tqs.penedomove.notification;

import java.time.Instant;

public record Notification(String id, String type, String message, Instant createdAt, Instant readAt) {
}
