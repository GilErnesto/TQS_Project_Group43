package pt.ua.tqs.penedomove.account;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
class InMemoryAccountRepository implements AccountRepository {

    private final Map<String, Account> accountsByEmail= new ConcurrentHashMap<>();

    @Override
    public Optional<Account> findByEmail(String email) {
        return Optional.ofNullable(accountsByEmail.get(email));
    }

    @Override
    public boolean add(Account account) {
        return accountsByEmail.putIfAbsent(account.email(), account) == null;
    }
}
