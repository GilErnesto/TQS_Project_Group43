package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@SpringBootTest
@Transactional
class AccountUserDetailsServiceIT {

    @Autowired
    private AccountRepository repository;

    @Autowired
    private AccountUserDetailsService service;

    @Test
    void knownEmailLoadsHashAndRoleAuthority() {
        repository.add(new Account(Fixtures.uuid(), "Rui", "uds-rui@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));

        var details= service.loadUserByUsername("uds-rui@example.com");

        assertThat(details.getUsername()).isEqualTo("uds-rui@example.com");
        assertThat(details.getPassword()).isEqualTo("hash");
        assertThat(details.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_TECHNICIAN");
    }

    @Test
    void emailLookupIgnoresCaseAndSpaces() {
        repository.add(new Account(Fixtures.uuid(), "Rui", "uds-rui@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));

        assertThat(service.loadUserByUsername("  UDS-RUI@Example.com ").getUsername()).isEqualTo("uds-rui@example.com");
    }

    @Test
    void unknownEmailIsNotFound() {
        assertThatThrownBy(() -> service.loadUserByUsername("none@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void onlyAnActiveAccountIsEnabled() {
        repository.add(new Account(Fixtures.uuid(), "A", "active@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        repository.add(new Account(Fixtures.uuid(), "B", "pending@example.com", null, Role.TECHNICIAN, null, AccountStatus.PENDING_PASSWORD));
        repository.add(new Account(Fixtures.uuid(), "C", "off@example.com", "hash", Role.USER, null, AccountStatus.DEACTIVATED));

        assertThat(service.loadUserByUsername("active@example.com").isEnabled()).isTrue();
        assertThat(service.loadUserByUsername("pending@example.com").isEnabled()).isFalse();
        assertThat(service.loadUserByUsername("off@example.com").isEnabled()).isFalse();
    }
}
