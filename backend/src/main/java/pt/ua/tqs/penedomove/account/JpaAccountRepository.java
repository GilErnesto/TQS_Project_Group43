package pt.ua.tqs.penedomove.account;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Repository
class JpaAccountRepository implements AccountRepository {

    private final AccountJpaRepository accounts;
    private final EntityManager entityManager;

    JpaAccountRepository(AccountJpaRepository accounts, EntityManager entityManager) {
        this.accounts= accounts;
        this.entityManager= entityManager;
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
    public List<Account> findAll() {
        return accounts.findAllByOrderByNameAscEmailAsc().stream().map(AccountEntity::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean add(Account account) {
        return add(account, null);
    }

    @Override
    @Transactional
    public boolean add(Account account, Instant termsAcceptedAt) {
        if (accounts.existsByEmail(account.email())) {
            return false;
        }
        try {
            entityManager.persist(AccountEntity.of(account, termsAcceptedAt));
            entityManager.flush();
            return true;
        } catch (PersistenceException e) {
            return false;
        }
    }

    @Override
    public void replace(Account account) {
        accounts.saveAndFlush(AccountEntity.of(account));
    }
}
