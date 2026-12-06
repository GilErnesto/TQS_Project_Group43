package pt.ua.tqs.penedomove.hub;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.organisation.ClientRepository;

@Service
class HubAdministrationService {

    private final HubRepository hubs;
    private final HubChangeRepository changes;
    private final ClientRepository clients;
    private final Clock clock;

    HubAdministrationService(HubRepository hubs, HubChangeRepository changes, ClientRepository clients, Clock clock) {
        this.hubs= hubs;
        this.changes= changes;
        this.clients= clients;
        this.clock= clock;
    }

    @Transactional
    Hub create(String adminEmail, NewHub hub) {
        var code= normalised(hub.code());
        if (hubs.codeTaken(code)) {
            throw new HubCodeTakenException();
        }
        var client= clients.findById(hub.clientId()).orElseThrow(() -> new InvalidHubException("Unknown client"));
        var terms= hub.terms();
        try {
            hubs.add(code, client.id(), terms);
        } catch (DuplicateKeyException e) {
            throw new HubCodeTakenException();
        }
        changes.add(new HubChange(code, HubChangeAction.CREATED, null, terms, adminEmail, clock.instant()));
        return hub(code);
    }

    List<Hub> hubs(String clientId) {
        return hubs.findAll(clientId);
    }

    Hub hub(String code) {
        return hubs.find(normalised(code)).orElseThrow(HubNotFoundException::new);
    }

    @Transactional
    Hub update(String adminEmail, String code, HubTerms terms) {
        var current= locked(code);
        if (terms.capacity() < current.vehicles()) {
            throw new CapacityBelowVehiclesException();
        }
        hubs.update(current.code(), terms);
        changes.add(new HubChange(
                current.code(), HubChangeAction.UPDATED, current.terms(), terms, adminEmail, clock.instant()));
        return hub(current.code());
    }

    @Transactional
    void remove(String adminEmail, String code) {
        var current= locked(code);
        if (hubs.inUse(current.code())) {
            throw new HubInUseException();
        }
        var now= clock.instant();
        hubs.markRemoved(current.code(), now);
        changes.add(new HubChange(current.code(), HubChangeAction.REMOVED, current.terms(), null, adminEmail, now));
    }

    List<HubChange> changes(String hubCode) {
        return changes.list(hubCode == null ? null : normalised(hubCode));
    }

    private Hub locked(String code) {
        return hubs.lock(normalised(code)).orElseThrow(HubNotFoundException::new);
    }

    private static String normalised(String code) {
        return code.toUpperCase(Locale.ROOT);
    }
}
