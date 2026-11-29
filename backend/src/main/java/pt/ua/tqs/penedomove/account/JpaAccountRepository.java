package pt.ua.tqs.penedomove.account;

import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Component
class JpaAccountRepository implements AccountRepository {

    private final AccountJpaRepository accounts;

    JpaAccountRepository(AccountJpaRepository accounts) {
        this.accounts= accounts;
    }

    @Override
    public Optional<Account> findByEmail(String email) {
        return accounts.findByEmail(email).map(AccountEntity::toDomain);
    }

    @Override
    public Optional<Account> findById(String id) {
        return Uuids.parse(id).flatMap(accounts::findById).map(AccountEntity::toDomain);
    }

    @Override
    public List<Account> findByClientId(String clientId) {
        return Uuids.parse(clientId)
                .map(uuid -> accounts.findByClientIdOrderByEmail(uuid).stream().map(AccountEntity::toDomain).toList())
                .orElse(List.of());
    }

    @Override
    public boolean add(Account account) {
        if (accounts.existsByEmail(account.email())) {
            return false;
        }
        try {
            accounts.saveAndFlush(AccountEntity.of(account));
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }

    @Override
    public void replace(Account account) {
        accounts.saveAndFlush(AccountEntity.of(account));
    }
}
