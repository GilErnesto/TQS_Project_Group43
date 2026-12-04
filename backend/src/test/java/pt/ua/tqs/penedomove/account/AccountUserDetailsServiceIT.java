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
        // Testa: que o carregamento de utilizador para o Spring Security devolve o hash e a autoridade do papel.
        // Como: insere uma conta TECHNICIAN ativa com hash "hash" e pede o UserDetails pelo email.
        // Espera: username com o email, password "hash" e como única autoridade ROLE_TECHNICIAN.
        repository.add(new Account(Fixtures.uuid(), "Rui", "uds-rui@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));

        var details= service.loadUserByUsername("uds-rui@example.com");

        assertThat(details.getUsername()).isEqualTo("uds-rui@example.com");
        assertThat(details.getPassword()).isEqualTo("hash");
        assertThat(details.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_TECHNICIAN");
    }

    @Test
    void emailLookupIgnoresCaseAndSpaces() {
        // Testa: que a pesquisa por email ignora maiúsculas e espaços à volta.
        // Como: insere uma conta USER com "uds-rui@example.com" e pede o utilizador com "  UDS-RUI@Example.com ".
        // Espera: o username devolvido é "uds-rui@example.com".
        repository.add(new Account(Fixtures.uuid(), "Rui", "uds-rui@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));

        assertThat(service.loadUserByUsername("  UDS-RUI@Example.com ").getUsername()).isEqualTo("uds-rui@example.com");
    }

    @Test
    void unknownEmailIsNotFound() {
        // Testa: que um email desconhecido não carrega nenhum utilizador.
        // Como: pede o UserDetails de "none@example.com" sem ter inserido nenhuma conta.
        // Espera: UsernameNotFoundException.
        assertThatThrownBy(() -> service.loadUserByUsername("none@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void onlyAnActiveAccountIsEnabled() {
        // Testa: que só uma conta ativa fica habilitada no Spring Security.
        // Como: insere três contas, ACTIVE, PENDING_PASSWORD e DEACTIVATED, e pede o isEnabled de cada uma.
        // Espera: true para a conta ativa e false para a pendente e para a desativada.
        repository.add(new Account(Fixtures.uuid(), "A", "active@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        repository.add(new Account(Fixtures.uuid(), "B", "pending@example.com", null, Role.TECHNICIAN, null, AccountStatus.PENDING_PASSWORD));
        repository.add(new Account(Fixtures.uuid(), "C", "off@example.com", "hash", Role.USER, null, AccountStatus.DEACTIVATED));

        assertThat(service.loadUserByUsername("active@example.com").isEnabled()).isTrue();
        assertThat(service.loadUserByUsername("pending@example.com").isEnabled()).isFalse();
        assertThat(service.loadUserByUsername("off@example.com").isEnabled()).isFalse();
    }
}
