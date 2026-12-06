package pt.ua.tqs.penedomove.zone;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.organisation.ClientRepository;

@Service
class ZoneAdministrationService {

    private final ZoneRepository zones;
    private final ClientRepository clients;
    private final Clock clock;

    ZoneAdministrationService(ZoneRepository zones, ClientRepository clients, Clock clock) {
        this.zones= zones;
        this.clients= clients;
        this.clock= clock;
    }

    @Transactional
    Zone create(NewZone zone) {
        var client= clients.findById(zone.clientId()).orElseThrow(() -> new InvalidZoneException("Unknown client"));
        var area= zone.area().toString();
        if (!zones.validArea(area)) {
            throw new InvalidZoneException("The area must be a valid GeoJSON Polygon or MultiPolygon");
        }
        var id= UUID.randomUUID().toString();
        zones.add(id, client.id(), zone.name().strip(), area);
        return zones.find(id).orElseThrow(ZoneNotFoundException::new);
    }

    List<Zone> zones(String clientId) {
        return zones.findAll(clientId);
    }

    @Transactional
    void remove(String id) {
        zones.find(id).orElseThrow(ZoneNotFoundException::new);
        zones.markRemoved(id, clock.instant());
    }
}
