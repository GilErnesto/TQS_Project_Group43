package pt.ua.tqs.penedomove.organisation;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ClientAdministrationService {

    private final ClientRepository clients;
    private final ClientChangeRepository changes;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ClientAdministrationService(
            ClientRepository clients, ClientChangeRepository changes, ApplicationEventPublisher events, Clock clock) {
        this.clients= clients;
        this.changes= changes;
        this.events= events;
        this.clock= clock;
    }

    @Transactional
    ClientDetails register(String adminEmail, ClientTerms terms) {
        if (clients.nameTaken(terms.name(), null)) {
            throw new ClientNameTakenException();
        }
        var client= ClientDetails.of(UUID.randomUUID().toString(), terms);
        try {
            clients.register(client);
        } catch (DataIntegrityViolationException e) {
            throw new ClientNameTakenException();
        }
        changes.add(new ClientChange(client.id(), ClientChangeAction.CREATED, null, terms, adminEmail, clock.instant()));
        return client;
    }

    List<ClientDetails> clients() {
        return clients.findAllDetails();
    }

    ClientDetails client(String id) {
        return clients.findDetails(id).orElseThrow(ClientNotFoundException::new);
    }

    @Transactional
    ClientDetails update(String adminEmail, String id, ClientTerms terms) {
        var current= client(id);
        if (clients.nameTaken(terms.name(), id)) {
            throw new ClientNameTakenException();
        }
        var updated= ClientDetails.of(id, terms);
        try {
            clients.replace(updated);
        } catch (DataIntegrityViolationException e) {
            throw new ClientNameTakenException();
        }
        changes.add(new ClientChange(
                id, ClientChangeAction.UPDATED, current.terms(), terms, adminEmail, clock.instant()));
        return updated;
    }

    @Transactional
    void remove(String adminEmail, String id) {
        var current= client(id);
        if (clients.inUse(id)) {
            throw new ClientInUseException();
        }
        var now= clock.instant();
        clients.markRemoved(id, now);
        changes.add(new ClientChange(id, ClientChangeAction.REMOVED, current.terms(), null, adminEmail, now));
        events.publishEvent(new ClientRemoved(id));
    }

    List<ClientChange> changes(String clientId) {
        return changes.list(clientId);
    }
}
