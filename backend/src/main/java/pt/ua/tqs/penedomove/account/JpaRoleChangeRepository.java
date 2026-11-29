package pt.ua.tqs.penedomove.account;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class JpaRoleChangeRepository implements RoleChangeRepository {

    private final RoleChangeJpaRepository changes;
    private final AccountJpaRepository accounts;

    JpaRoleChangeRepository(RoleChangeJpaRepository changes, AccountJpaRepository accounts) {
        this.changes= changes;
        this.accounts= accounts;
    }

    @Override
    public void record(RoleChange change) {
        var author= accounts.findByEmail(change.author())
                .orElseThrow(() -> new IllegalArgumentException("Unknown author: " + change.author()));
        changes.saveAndFlush(new RoleChangeEntity(
                UUID.fromString(change.accountId()), change.from(), change.to(),
                UUID.fromString(author.toDomain().id()), change.at()));
    }

    @Override
    public List<RoleChange> all() {
        return changes.findAllByOrderByChangedAtAsc().stream()
                .map(entity -> new RoleChange(
                        entity.accountId().toString(),
                        entity.fromRole(),
                        entity.toRole(),
                        accounts.findById(entity.authorId()).map(author -> author.toDomain().email()).orElse(null),
                        entity.changedAt()))
                .toList();
    }
}
