package pt.ua.tqs.penedomove.resident;

import java.util.List;
import java.util.Optional;

interface ResidentRequestRepository {

    Optional<ResidentRequest> findById(String id);

    List<ResidentRequest> findByAccountId(String accountId);

    List<ResidentRequest> findByClientId(String clientId);

    void add(ResidentRequest request);

    void replace(ResidentRequest request);
}
