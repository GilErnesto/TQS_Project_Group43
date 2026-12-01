package pt.ua.tqs.penedomove.resident;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.organisation.ClientRepository;

@Service
public class ResidentService {

    private final ResidentRequestRepository repository;
    private final ClientRepository clients;
    private final Clock clock;

    ResidentService(ResidentRequestRepository repository, ClientRepository clients, Clock clock) {
        this.repository= repository;
        this.clients= clients;
        this.clock= clock;
    }

    public void requireClient(String clientId) {
        if (clients.findById(clientId).isEmpty()) {
            throw new UnknownClientException(clientId);
        }
    }

    public synchronized ResidentRequest request(String accountId, String clientId) {
        requireClient(clientId);
        var blocked= repository.findByAccountId(accountId).stream()
                .anyMatch(request -> request.clientId().equals(clientId) && request.status() != ResidentStatus.REJECTED);
        if (blocked) {
            throw new ResidentRequestExistsException(clientId);
        }
        var request= new ResidentRequest(
                UUID.randomUUID().toString(), accountId, clientId, ResidentStatus.PENDING, clock.instant());
        repository.add(request);
        return request;
    }

    public List<ResidentRequest> requestsOf(String accountId) {
        return repository.findByAccountId(accountId);
    }

    public List<ResidentRequest> requestsFor(String clientId) {
        return repository.findByClientId(clientId).stream()
                .sorted(Comparator.comparing(ResidentRequest::requestedAt).reversed())
                .toList();
    }

    public boolean isApprovedResident(String accountId, String clientId) {
        return repository.findByAccountId(accountId).stream()
                .anyMatch(request -> request.clientId().equals(clientId) && request.status() == ResidentStatus.APPROVED);
    }

    public Set<String> approvedClientIds(String accountId) {
        return repository.findByAccountId(accountId).stream()
                .filter(request -> request.status() == ResidentStatus.APPROVED)
                .map(ResidentRequest::clientId)
                .collect(Collectors.toSet());
    }

    public List<String> approvedAccountIds(String clientId) {
        return repository.findByClientId(clientId).stream()
                .filter(request -> request.status() == ResidentStatus.APPROVED)
                .map(ResidentRequest::accountId)
                .distinct()
                .toList();
    }

    public ResidentRequest approve(String clientId, String requestId) {
        return decide(clientId, requestId, ResidentStatus.APPROVED);
    }

    public ResidentRequest reject(String clientId, String requestId) {
        return decide(clientId, requestId, ResidentStatus.REJECTED);
    }

    private synchronized ResidentRequest decide(String clientId, String requestId, ResidentStatus outcome) {
        var request= repository.findById(requestId)
                .filter(found -> found.clientId().equals(clientId))
                .orElseThrow(ResidentRequestNotFoundException::new);
        if (request.status() != ResidentStatus.PENDING) {
            throw new ResidentRequestAlreadyDecidedException();
        }
        var decided= new ResidentRequest(
                request.id(), request.accountId(), request.clientId(), outcome, request.requestedAt());
        repository.replace(decided);
        return decided;
    }
}
