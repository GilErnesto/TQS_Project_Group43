package pt.ua.tqs.penedomove.zone;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ZoneRepository {

    boolean validArea(String geoJson);

    void add(String id, String clientId, String name, String geoJson);

    Optional<Zone> find(String id);

    List<Zone> findAll(String clientId);

    void markRemoved(String id, Instant at);

    ZoneCheck check(String clientId, double lat, double lon);
}
