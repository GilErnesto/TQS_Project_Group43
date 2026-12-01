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
        repository.add(new Account("1", "Rui", "rui@example.com", "hash", Role.TECHNICIAN, null));

        var details= service.loadUserByUsername("rui@example.com");

        assertThat(details.getUsername()).isEqualTo("rui@example.com");
        assertThat(details.getPassword()).isEqualTo("hash");
        assertThat(details.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_TECHNICIAN");
    }

    @Test
    void emailLookupIgnoresCaseAndSpaces() {
        repository.add(new Account("1", "Rui", "rui@example.com", "hash", Role.USER, null));

        assertThat(service.loadUserByUsername("  RUI@Example.com ").getUsername()).isEqualTo("rui@example.com");
    }

    @Test
    void unknownEmailIsNotFound() {
        assertThatThrownBy(() -> service.loadUserByUsername("none@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
