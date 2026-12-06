package pt.ua.tqs.penedomove.zone;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ZoneAlertRepository {

    Optional<ActiveTrip> activeTrip(String vehicleCode);

    Optional<Episode> currentEpisode(String tripId);

    String open(NewZoneAlert alert);

    void updatePosition(String alertId, double lat, double lon, Instant readingAt);

    void endEpisode(String alertId, Instant at);

    void close(String alertId, String adminEmail, Instant at);

    Optional<ZoneAlertView> find(String alertId);

    List<ZoneAlertView> list(ZoneAlertStatus status);
}
