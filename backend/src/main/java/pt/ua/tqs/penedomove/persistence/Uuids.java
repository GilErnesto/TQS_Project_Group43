package pt.ua.tqs.penedomove.persistence;

import java.util.Optional;
import java.util.UUID;

public final class Uuids {

    public static Optional<UUID> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static UUID orNull(String value) {
        return parse(value).orElse(null);
    }

    public static String text(UUID value) {
        return value == null ? null : value.toString();
    }

    private Uuids() {
    }
}
