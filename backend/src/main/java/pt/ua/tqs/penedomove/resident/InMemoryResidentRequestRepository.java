package pt.ua.tqs.penedomove.resident;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
class InMemoryResidentRequestRepository implements ResidentRequestRepository {

    private final Map<String, ResidentRequest> requests= new ConcurrentHashMap<>();

    @Override
    public Optional<ResidentRequest> findById(String id) {
        return Optional.ofNullable(requests.get(id));
    }

    @Override
    public List<ResidentRequest> findByAccountId(String accountId) {
        return requests.values().stream().filter(request -> request.accountId().equals(accountId)).toList();
    }

    @Override
    public List<ResidentRequest> findByClientId(String clientId) {
        return requests.values().stream().filter(request -> request.clientId().equals(clientId)).toList();
    }

    @Override
    public void save(ResidentRequest request) {
        requests.put(request.id(), request);
    }
}
