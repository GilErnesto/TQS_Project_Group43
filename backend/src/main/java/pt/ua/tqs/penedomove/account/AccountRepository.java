package pt.ua.tqs.penedomove.account;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AccountRepository {

    Optional<Account> findByEmail(String email);

    Optional<Account> findById(String id);

    List<Account> findByClientId(String clientId);

    List<Account> findAll();

    boolean add(Account account);

    boolean add(Account account, Instant termsAcceptedAt);

    void replace(Account account);
}
