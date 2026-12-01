package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InMemoryAccountRepositoryTest {

    private static Account account(String id, String email) {
        return new Account(id, "Emma", email, "hash", Role.USER);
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
}
