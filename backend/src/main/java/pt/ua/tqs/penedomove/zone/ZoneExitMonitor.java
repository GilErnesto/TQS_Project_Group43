package pt.ua.tqs.penedomove.zone;

import java.time.Clock;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.notification.NotificationRepository;
import pt.ua.tqs.penedomove.vehicle.VehiclePositionReported;

@Component
class ZoneExitMonitor {

    private static final String WARNING= "O veículo %s saiu da zona permitida. Volte à zona.";

    private final ZoneRepository zones;
    private final ZoneAlertRepository alerts;
    private final NotificationRepository notifications;
    private final Clock clock;

    ZoneExitMonitor(ZoneRepository zones, ZoneAlertRepository alerts, NotificationRepository notifications, Clock clock) {
        this.zones= zones;
        this.alerts= alerts;
        this.notifications= notifications;
        this.clock= clock;
    }

    @EventListener
    void on(VehiclePositionReported reading) {
        var trip= alerts.activeTrip(reading.vehicleId());
        if (trip.isEmpty()) {
            return;
        }
        var check= zones.check(trip.get().clientId(), reading.lat(), reading.lon());
        if (!check.hasZones()) {
            return;
        }
        var episode= alerts.currentEpisode(trip.get().tripId());
        if (check.inside()) {
            episode.ifPresent(current -> alerts.endEpisode(current.alertId(), reading.readingAt()));
        } else if (episode.isEmpty()) {
            raise(trip.get(), check.nearestZoneId(), reading);
        } else if (episode.get().status() == ZoneAlertStatus.OPEN) {
            alerts.updatePosition(episode.get().alertId(), reading.lat(), reading.lon(), reading.readingAt());
        }
    }

    private void raise(ActiveTrip trip, String zoneId, VehiclePositionReported reading) {
        var now= clock.instant();
        alerts.open(new NewZoneAlert(trip.tripId(), reading.vehicleId(), trip.accountId(), zoneId, reading.lat(),
                reading.lon(), reading.readingAt(), now));
        notifications.add(trip.accountId(), "ZONE_EXIT", WARNING.formatted(reading.vehicleId()), now);
    }
}
