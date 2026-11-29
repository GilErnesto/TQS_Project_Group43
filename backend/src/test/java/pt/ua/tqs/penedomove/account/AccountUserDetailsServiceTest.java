package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class AccountUserDetailsServiceTest {

    private final InMemoryAccountRepository repository= new InMemoryAccountRepository();
    private final AccountUserDetailsService service= new AccountUserDetailsService(repository);

    @Test
    void knownEmailLoadsHashAndRoleAuthority() {
        repository.add(new Account("1", "Rui", "rui@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));

        var details= service.loadUserByUsername("rui@example.com");

        assertThat(details.getUsername()).isEqualTo("rui@example.com");
        assertThat(details.getPassword()).isEqualTo("hash");
        assertThat(details.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_TECHNICIAN");
    }

    @Test
    void emailLookupIgnoresCaseAndSpaces() {
        repository.add(new Account("1", "Rui", "rui@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));

        assertThat(service.loadUserByUsername("  RUI@Example.com ").getUsername()).isEqualTo("rui@example.com");
    }

    @Test
    void unknownEmailIsNotFound() {
        assertThatThrownBy(() -> service.loadUserByUsername("none@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void onlyAnActiveAccountIsEnabled() {
        repository.add(new Account("1", "A", "active@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        repository.add(new Account("2", "B", "pending@example.com", null, Role.TECHNICIAN, null, AccountStatus.PENDING_PASSWORD));
        repository.add(new Account("3", "C", "off@example.com", "hash", Role.USER, null, AccountStatus.DEACTIVATED));

        assertThat(service.loadUserByUsername("active@example.com").isEnabled()).isTrue();
        assertThat(service.loadUserByUsername("pending@example.com").isEnabled()).isFalse();
        assertThat(service.loadUserByUsername("off@example.com").isEnabled()).isFalse();
    }
}
