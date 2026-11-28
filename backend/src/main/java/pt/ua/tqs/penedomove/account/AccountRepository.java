package pt.ua.tqs.penedomove.account;

import java.util.Optional;

public interface AccountRepository {

    Optional<Account> findByEmail(String email);

    Optional<Account> findById(String id);

    boolean add(Account account);

    void replace(Account account);
}
