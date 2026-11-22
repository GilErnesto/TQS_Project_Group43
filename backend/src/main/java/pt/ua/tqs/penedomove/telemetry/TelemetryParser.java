package pt.ua.tqs.penedomove.telemetry;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class TelemetryParser {

    private static final Set<String> FIELDS=
            Set.of("vehicleId", "timestamp", "batteryPercent", "position", "hubId", "locked", "fault");
    private static final Set<String> FAULT_CODES= Set.of("MOTOR", "BRAKE", "BATTERY", "GPS");

    private final JsonMapper mapper= new JsonMapper();

    public TelemetryReading parse(String json) {
        var root= readTree(json);
        requireOnlyFields(root, FIELDS);
        var position= required(root, "position");
        requireOnlyFields(position, Set.of("lat", "lon"));
        return new TelemetryReading(
                text(root, "vehicleId"),
                timestamp(root),
                battery(root),
                coordinate(position, "lat", 90),
                coordinate(position, "lon", 180),
                nullableText(root, "hubId"),
                flag(root, "locked"),
                faultCode(root));
    }

    private JsonNode readTree(String json) {
        try {
            return mapper.readTree(json);
        } catch (JacksonException e) {
            throw new InvalidTelemetryException("payload is not valid JSON", e);
        }
    }

    private static void requireOnlyFields(JsonNode node, Set<String> allowed) {
        if (!node.isObject()) {
            throw new InvalidTelemetryException("expected a JSON object");
        }
        for (var name : node.propertyNames()) {
            if (!allowed.contains(name)) {
                throw new InvalidTelemetryException("unexpected field: " + name);
            }
        }
    }

    private static JsonNode required(JsonNode node, String field) {
        var value= node.get(field);
        if (value == null) {
            throw new InvalidTelemetryException("missing field: " + field);
        }
        return value;
    }

    private static String text(JsonNode node, String field) {
        var value= required(node, field);
        if (!value.isString() || value.stringValue().isEmpty()) {
            throw new InvalidTelemetryException("field must be a non-empty string: " + field);
        }
        return value.stringValue();
    }

    private static String nullableText(JsonNode node, String field) {
        var value= required(node, field);
        if (value.isNull()) {
            return null;
        }
        return text(node, field);
    }

    private static Instant timestamp(JsonNode node) {
        try {
            return Instant.parse(text(node, "timestamp"));
        } catch (DateTimeParseException e) {
            throw new InvalidTelemetryException("timestamp is not ISO-8601", e);
        }
    }

    private static int battery(JsonNode node) {
        var value= required(node, "batteryPercent");
        if (!value.isInt() || value.intValue() < 0 || value.intValue() > 100) {
            throw new InvalidTelemetryException("batteryPercent must be an integer from 0 to 100");
        }
        return value.intValue();
    }

    private static double coordinate(JsonNode node, String field, double limit) {
        var value= required(node, field);
        if (!value.isNumber() || Math.abs(value.doubleValue()) > limit) {
            throw new InvalidTelemetryException(field + " is out of range");
        }
        return value.doubleValue();
    }

    private static boolean flag(JsonNode node, String field) {
        var value= required(node, field);
        if (!value.isBoolean()) {
            throw new InvalidTelemetryException("field must be a boolean: " + field);
        }
        return value.booleanValue();
    }

    private static String faultCode(JsonNode node) {
        var fault= required(node, "fault");
        if (fault.isNull()) {
            return null;
        }
        requireOnlyFields(fault, Set.of("code"));
        var code= text(fault, "code");
        if (!FAULT_CODES.contains(code)) {
            throw new InvalidTelemetryException("unknown fault code: " + code);
        }
        return code;
    }
}
