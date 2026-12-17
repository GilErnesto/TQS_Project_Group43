package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class RoleChangeServiceIT {

    private static final Instant NOW= Instant.parse("2026-11-28T12:00:00Z");

    @Autowired
    private AccountRepository repository;

    @Autowired
    private RoleChangeRepository changes;

    private RoleChangeService service;
    private ListAppender<ILoggingEvent> logs;
    private Logger logger;
    private String emma;

    @BeforeEach
    void setUp() {
        service= new RoleChangeService(repository, changes, Clock.fixed(NOW, ZoneOffset.UTC));
        emma= Fixtures.uuid();
        repository.add(new Account(emma, "Emma", "rcs-emma@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        repository.add(new Account(Fixtures.uuid(), "Other", "rcs-other-admin@example.com", "hash", Role.ADMIN, null,
                AccountStatus.ACTIVE));
        logger= (Logger) LoggerFactory.getLogger(RoleChangeService.class);
        logs= new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    private List<RoleChange> changesOf(String accountId) {
        return service.changes().stream().filter(change -> change.accountId().equals(accountId)).toList();
    }

    @Test
    void changingRoleUpdatesTheAccountAndKeepsTheOtherFields() {
        // Testa: que alterar o papel atualiza a conta e mantém os restantes campos.
        // Como: altera o papel de Emma de USER para TECHNICIAN com o autor "admin" e lê a conta gravada.
        // Espera: conta devolvida igual à esperada, com papel TECHNICIAN, e o repositório com a mesma conta.
        var updated= service.changeRole(emma, Role.TECHNICIAN, "admin");

        assertThat(updated).isEqualTo(
                new Account(emma, "Emma", "rcs-emma@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));
        assertThat(repository.findById(emma)).contains(updated);
    }

    @Test
    void changingAManagerToAnotherRoleClearsTheOrganisation() {
        // Testa: que tirar o papel de gestor a uma conta com cliente remove o clientId.
        // Como: cria a conta Rui de DEMO_CLIENT como CLIENT_MANAGER e muda o papel para TECHNICIAN.
        // Espera: a conta devolvida e a gravada têm clientId nulo.
        var rui= Fixtures.uuid();
        repository.add(new Account(rui, "Rui", "rcs-rui@example.com", "hash", Role.CLIENT_MANAGER, Fixtures.DEMO_CLIENT, AccountStatus.ACTIVE));

        assertThat(service.changeRole(rui, Role.TECHNICIAN, "admin").clientId()).isNull();
        assertThat(repository.findById(rui).orElseThrow().clientId()).isNull();
    }

    @Test
    void anAdminCannotChangeTheirOwnRole() {
        // Testa: que um administrador não pode alterar o próprio papel.
        // Como: tenta mudar a conta de Emma com o autor igual ao seu email e depois lê papel e alterações.
        // Espera: SelfRoleChangeException, papel USER mantido e nenhuma alteração registada.
        assertThatThrownBy(() -> service.changeRole(emma, Role.ADMIN, "rcs-emma@example.com"))
                .isInstanceOf(SelfRoleChangeException.class)
                .hasMessage("An admin cannot change their own role");

        assertThat(repository.findById(emma).orElseThrow().role()).isEqualTo(Role.USER);
        assertThat(changesOf(emma)).isEmpty();
    }

    @Test
    void clientManagerRoleNeedsAnOrganisation() {
        // Testa: que dar o papel de gestor de cliente a uma conta sem cliente é recusado e não grava nada.
        // Como: tenta mudar Emma, sem cliente, para CLIENT_MANAGER e depois lê o papel e as alterações.
        // Espera: InvalidStaffAccountException, papel USER mantido e nenhuma alteração registada.
        assertThatThrownBy(() -> service.changeRole(emma, Role.CLIENT_MANAGER, "admin"))
                .isInstanceOf(InvalidStaffAccountException.class);

        assertThat(repository.findById(emma).orElseThrow().role()).isEqualTo(Role.USER);
        assertThat(changesOf(emma)).isEmpty();
    }

    @Test
    void everyChangeIsRecordedWithAuthorAndTime() {
        // Testa: que cada alteração de papel fica registada com autor e hora.
        // Como: muda Emma para TECHNICIAN com o autor "admin" e depois para ADMIN com o email do outro administrador.
        // Espera: exatamente duas alterações, USER para TECHNICIAN por "admin" e TECHNICIAN para ADMIN pelo outro email.
        service.changeRole(emma, Role.TECHNICIAN, "admin");
        service.changeRole(emma, Role.ADMIN, "rcs-other-admin@example.com");

        assertThat(changesOf(emma)).containsExactly(
                new RoleChange(emma, Role.USER, Role.TECHNICIAN, "admin", NOW),
                new RoleChange(emma, Role.TECHNICIAN, Role.ADMIN, "rcs-other-admin@example.com", NOW));
    }

    @Test
    void everyChangeIsAlsoLoggedWithAuthorAndTime() {
        // Testa: que cada alteração de papel também fica escrita no log com autor e hora.
        // Como: muda Emma para ADMIN com o autor "admin" e lê o único evento capturado pelo ListAppender.
        // Espera: uma única mensagem com o id de Emma, USER, ADMIN, "admin" e a hora fixa.
        service.changeRole(emma, Role.ADMIN, "admin");

        assertThat(logs.list).singleElement().satisfies(event ->
                assertThat(event.getFormattedMessage()).contains(emma, "USER", "ADMIN", "admin", NOW.toString()));
    }

    @Test
    void settingTheSameRoleChangesNothingAndRecordsNothing() {
        // Testa: que repetir o mesmo papel não altera a conta nem regista nada.
        // Como: muda Emma de USER para USER com o autor "admin".
        // Espera: papel USER, nenhuma alteração registada e nenhum evento de log.
        var unchanged= service.changeRole(emma, Role.USER, "admin");

        assertThat(unchanged.role()).isEqualTo(Role.USER);
        assertThat(changesOf(emma)).isEmpty();
        assertThat(logs.list).isEmpty();
    }

    @Test
    void unknownAccountFailsAndRecordsNothing() {
        // Testa: que alterar o papel de uma conta inexistente falha com AccountNotFoundException.
        // Como: chama changeRole com o id "nope" e o autor "admin".
        // Espera: AccountNotFoundException.
        assertThatThrownBy(() -> service.changeRole("nope", Role.ADMIN, "admin"))
                .isInstanceOf(AccountNotFoundException.class);
    }
}
