package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.testdata.Fixtures.DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.OTHER_DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaAccountRepositoryIT {

    @Autowired
    private AccountRepository repository;

    private static Account account(String id, String email, Role role, String clientId) {
        return new Account(id, "Emma", email, "hash", role, clientId, AccountStatus.ACTIVE);
    }

    @Test
    void addedAccountIsFoundByEmailAndById() {
        var account= account(uuid(), "repo-emma@example.com", Role.USER, null);

        assertThat(repository.add(account)).isTrue();

        assertThat(repository.findByEmail("repo-emma@example.com")).contains(account);
        assertThat(repository.findById(account.id())).contains(account);
    }

    @Test
    void secondAccountWithTheSameEmailIsRefused() {
        var first= account(uuid(), "repo-dup@example.com", Role.USER, null);
        repository.add(first);

        assertThat(repository.add(account(uuid(), "repo-dup@example.com", Role.USER, null))).isFalse();
        assertThat(repository.findByEmail("repo-dup@example.com")).contains(first);
    }

    @Test
    void unknownOrMalformedIdsAreNotFound() {
        assertThat(repository.findById(uuid())).isEmpty();
        assertThat(repository.findById("not-a-uuid")).isEmpty();
        assertThat(repository.findByEmail("nobody@example.com")).isEmpty();
        assertThat(repository.findByClientId("not-a-uuid")).isEmpty();
    }

    @Test
    void replaceUpdatesTheStoredAccount() {
        var account= account(uuid(), "repo-promote@example.com", Role.USER, null);
        repository.add(account);
        var promoted= new Account(account.id(), "Emma", account.email(), "hash", Role.ADMIN, null, AccountStatus.DEACTIVATED);

        repository.replace(promoted);

        assertThat(repository.findById(account.id())).contains(promoted);
    }

    @Test
    void findByClientIdReturnsOnlyThatOrganisationsAccounts() {
        var a1= account(uuid(), "repo-a1@example.com", Role.CLIENT_MANAGER, DEMO_CLIENT);
        var a2= account(uuid(), "repo-a2@example.com", Role.USER, DEMO_CLIENT);
        repository.add(a1);
        repository.add(a2);
        repository.add(account(uuid(), "repo-b1@example.com", Role.USER, OTHER_DEMO_CLIENT));

        assertThat(repository.findByClientId(DEMO_CLIENT)).contains(a1, a2)
                .allSatisfy(found -> assertThat(found.clientId()).isEqualTo(DEMO_CLIENT));
    }

    @Test
    void pendingAccountWithoutPasswordIsStored() {
        var pending= new Account(uuid(), "Sofia", "repo-pending@example.com", null, Role.TECHNICIAN, null,
                AccountStatus.PENDING_PASSWORD);

        repository.add(pending);

        assertThat(repository.findById(pending.id())).contains(pending);
    }
}
