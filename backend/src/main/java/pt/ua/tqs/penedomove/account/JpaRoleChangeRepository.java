package pt.ua.tqs.penedomove.account;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JpaRoleChangeRepository implements RoleChangeRepository {

    private final RoleChangeJpaRepository changes;
    private final AccountJpaRepository accounts;
    private final EntityManager entityManager;

    JpaRoleChangeRepository(RoleChangeJpaRepository changes, AccountJpaRepository accounts, EntityManager entityManager) {
        this.changes= changes;
        this.accounts= accounts;
        this.entityManager= entityManager;
    }

    @Override
    @Transactional
    public void record(RoleChange change) {
        var author= accounts.findByEmail(change.author())
                .orElseThrow(() -> new IllegalArgumentException("Unknown author: " + change.author()));
        entityManager.persist(new RoleChangeEntity(
                UUID.fromString(change.accountId()), change.from(), change.to(),
                UUID.fromString(author.toDomain().id()), change.at()));
        entityManager.flush();
    }

    @Override
    public List<RoleChange> all() {
        var entities= changes.findAllByOrderByChangedAtAsc();
        var authorIds= entities.stream().map(RoleChangeEntity::authorId).collect(Collectors.toSet());
        var emails= accounts.findAllById(authorIds).stream()
                .map(AccountEntity::toDomain)
                .collect(Collectors.toMap(account -> UUID.fromString(account.id()), Account::email));
        return entities.stream()
                .map(entity -> new RoleChange(
                        entity.accountId().toString(),
                        entity.fromRole(),
                        entity.toRole(),
                        emails.get(entity.authorId()),
                        entity.changedAt()))
                .toList();
    }
}
