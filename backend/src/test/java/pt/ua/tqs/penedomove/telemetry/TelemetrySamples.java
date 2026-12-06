package pt.ua.tqs.penedomove.telemetry;

import java.util.List;

final class TelemetrySamples {

    static final String VALID= """
            {"vehicleId":"EB-001","timestamp":"2026-11-22T18:00:00Z","batteryPercent":87,\
            "position":{"lat":40.64,"lon":-8.65},"hubId":"HUB-01","locked":true,"fault":null}""";

    static List<String> valid() {
        return List.of(
                VALID,
                VALID.replace("\"fault\":null", "\"fault\":{\"code\":\"MOTOR\"}"),
                VALID.replace("\"hubId\":\"HUB-01\"", "\"hubId\":null").replace("\"locked\":true", "\"locked\":false"),
                VALID.replace("\"batteryPercent\":87", "\"batteryPercent\":0"),
                VALID.replace("\"batteryPercent\":87", "\"batteryPercent\":100"));
    }

    static List<String> invalid() {
        return List.of(
                VALID.replace("\"batteryPercent\":87", "\"batteryPercent\":101"),
                VALID.replace("\"batteryPercent\":87", "\"batteryPercent\":-1"),
                VALID.replace("\"batteryPercent\":87", "\"batteryPercent\":50.5"),
                VALID.replace("\"batteryPercent\":87", "\"batteryPercent\":\"87\""),
                VALID.replace("\"fault\":null", "\"fault\":{\"code\":\"UNKNOWN\"}"),
                VALID.replace("\"fault\":null", "\"fault\":{}"),
                VALID.replace("\"locked\":true", "\"locked\":\"yes\""),
                VALID.replace("\"lat\":40.64", "\"lat\":91"),
                VALID.replace("\"lon\":-8.65", "\"lon\":-181"),
                VALID.replace("\"vehicleId\":\"EB-001\"", "\"vehicleId\":\"\""),
                VALID.replace("\"fault\":null", "\"fault\":null,\"extra\":1"),
                VALID.replace("\"vehicleId\":\"EB-001\",", ""),
                VALID.replace("\"timestamp\":\"2026-11-22T18:00:00Z\",", ""),
                VALID.replace("\"batteryPercent\":87,", ""),
                VALID.replace("\"position\":{\"lat\":40.64,\"lon\":-8.65},", ""),
                VALID.replace("\"hubId\":\"HUB-01\",", ""),
                VALID.replace("\"locked\":true,", ""),
                VALID.replace(",\"fault\":null", ""),
                "[]",
                "");
    }

    private TelemetrySamples() {
    }
}
