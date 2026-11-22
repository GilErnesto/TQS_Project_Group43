package pt.ua.tqs.penedomove.telemetry;

public interface TelemetryHandler {

    void handle(TelemetryReading reading);
}
