package pt.ua.tqs.penedomove.telemetry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class LoggingTelemetryHandler implements TelemetryHandler {

    private static final Logger LOG= LoggerFactory.getLogger(LoggingTelemetryHandler.class);

    @Override
    public void handle(TelemetryReading reading) {
        LOG.info(
                "Telemetry vehicle={} battery={}% locked={} hub={} fault={}",
                reading.vehicleId(),
                reading.batteryPercent(),
                reading.locked(),
                reading.hubId(),
                reading.faultCode());
    }
}
