package pt.ua.tqs.penedomove.hub;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface HubRepository {

    boolean codeTaken(String code);

    void add(String code, String clientId, HubTerms terms);

    Optional<Hub> find(String code);

    List<Hub> findAll(String clientId);

    Optional<Hub> lock(String code);

    void update(String code, HubTerms terms);

    boolean inUse(String code);

    void markRemoved(String code, Instant at);
}
