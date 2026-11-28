package pt.ua.tqs.penedomove.account;

import java.util.Optional;

public interface AccountRepository {

    Optional<Account> findByEmail(String email);

    boolean add(Account account);
}
