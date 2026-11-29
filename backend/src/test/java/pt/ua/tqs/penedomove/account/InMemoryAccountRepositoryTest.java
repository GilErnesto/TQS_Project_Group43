package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InMemoryAccountRepositoryTest {

    private static Account account(String id, String email) {
        return new Account(id, "Emma", email, "hash", Role.USER, null, AccountStatus.ACTIVE);
    }

    @Test
    void addStoresTheAccountByEmail() {
        var repository= new InMemoryAccountRepository();
        var account= account("1", "emma@example.com");

        assertThat(repository.add(account)).isTrue();
        assertThat(repository.findByEmail("emma@example.com")).contains(account);
    }

    @Test
    void addRefusesASecondAccountWithTheSameEmail() {
        var repository= new InMemoryAccountRepository();
        var first= account("1", "emma@example.com");
        repository.add(first);

        assertThat(repository.add(account("2", "emma@example.com"))).isFalse();
        assertThat(repository.findByEmail("emma@example.com")).contains(first);
    }

    @Test
    void unknownEmailIsNotFound() {
        assertThat(new InMemoryAccountRepository().findByEmail("none@example.com")).isEmpty();
    }

    @Test
    void findByIdLocatesAnAccountAndUnknownIdIsEmpty() {
        var repository= new InMemoryAccountRepository();
        var account= account("1", "emma@example.com");
        repository.add(account);

        assertThat(repository.findById("1")).contains(account);
        assertThat(repository.findById("2")).isEmpty();
    }

    @Test
    void replaceSwapsTheAccountWithTheSameEmail() {
        var repository= new InMemoryAccountRepository();
        repository.add(account("1", "emma@example.com"));
        var promoted= new Account("1", "Emma", "emma@example.com", "hash", Role.ADMIN, null, AccountStatus.ACTIVE);

        repository.replace(promoted);

        assertThat(repository.findByEmail("emma@example.com")).contains(promoted);
        assertThat(repository.findById("1")).contains(promoted);
    }

    @Test
    void findByClientIdReturnsOnlyThatOrganisationsAccounts() {
        var repository= new InMemoryAccountRepository();
        var a1= new Account("1", "A1", "a1@example.com", "hash", Role.CLIENT_MANAGER, "A", AccountStatus.ACTIVE);
        var a2= new Account("2", "A2", "a2@example.com", "hash", Role.USER, "A", AccountStatus.ACTIVE);
        repository.add(a1);
        repository.add(a2);
        repository.add(new Account("3", "B1", "b1@example.com", "hash", Role.USER, "B", AccountStatus.ACTIVE));
        repository.add(new Account("4", "Free", "free@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));

        assertThat(repository.findByClientId("A")).containsExactlyInAnyOrder(a1, a2);
        assertThat(repository.findByClientId("C")).isEmpty();
    }
}
