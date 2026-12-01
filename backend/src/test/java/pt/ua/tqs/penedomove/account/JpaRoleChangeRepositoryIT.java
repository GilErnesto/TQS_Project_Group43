package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaRoleChangeRepositoryIT {

    @Autowired
    private RoleChangeRepository changes;

    @Autowired
    private AccountRepository accounts;

    @Test
    void recordedChangesAreListedOldestFirstWithTheAuthorsEmail() {
        var target= uuid();
        accounts.add(new Account(target, "Emma", "rc-target@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        accounts.add(new Account(uuid(), "Boss", "rc-boss@example.com", "hash", Role.ADMIN, null, AccountStatus.ACTIVE));
        var first= new RoleChange(target, Role.USER, Role.TECHNICIAN, "rc-boss@example.com", Instant.parse("2026-11-29T10:00:00Z"));
        var second= new RoleChange(target, Role.TECHNICIAN, Role.USER, "rc-boss@example.com", Instant.parse("2026-11-29T11:00:00Z"));

        changes.record(second);
        changes.record(first);

        assertThat(changes.all()).containsSubsequence(first, second);
    }

    @Test
    void changeByAnUnknownAuthorIsRefused() {
        var target= uuid();
        accounts.add(new Account(target, "Emma", "rc-nobody@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));

        assertThatThrownBy(() -> changes.record(
                new RoleChange(target, Role.USER, Role.ADMIN, "ghost@example.com", Instant.now())))
                .isInstanceOf(InvalidDataAccessApiUsageException.class);
    }
}
