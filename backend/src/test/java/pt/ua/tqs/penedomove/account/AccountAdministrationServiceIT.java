package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.willThrow;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.mockito.Mockito;
import pt.ua.tqs.penedomove.mail.SimulatedEmailSender;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.resident.UnknownClientException;

@SpringBootTest
@Transactional
class AccountAdministrationServiceIT {

    private static final Instant NOW= Instant.parse("2026-11-29T10:00:00Z");

    @Autowired
    private AccountRepository accounts;
    @Autowired
    private PasswordSetupTokenRepository tokens;
    private SimulatedEmailSender mailer;
    private AccountAdministrationService service;

    @BeforeEach
    void setUp() {
        mailer= new SimulatedEmailSender();
        var residents= Mockito.mock(ResidentService.class);
        willThrow(new UnknownClientException("zzz")).given(residents).requireClient("zzz");
        service= new AccountAdministrationService(
                accounts, tokens, mailer, residents, new MutableClock(NOW), "http://app.test", Duration.ofHours(24));
    }

    @Test
    void clientManagerIsCreatedPendingAndLinkedToExactlyOneClient() {
        // Testa: que um gestor de cliente criado pela administração fica pendente e ligado a um cliente.
        // Como: cria um CLIENT_MANAGER com o email "  Carlos@Org.TEST " e o cliente de demonstração, e lê-o.
        // Espera: email em minúsculas e sem espaços, estado PENDING_PASSWORD, hash nulo e a conta encontrada pelo email.
        var account= service.createStaffAccount("Carlos", "  Carlos@Org.TEST ", Role.CLIENT_MANAGER, Fixtures.DEMO_CLIENT);

        assertThat(account.id()).isNotBlank();
        assertThat(account.email()).isEqualTo("carlos@org.test");
        assertThat(account.role()).isEqualTo(Role.CLIENT_MANAGER);
        assertThat(account.clientId()).isEqualTo(Fixtures.DEMO_CLIENT);
        assertThat(account.status()).isEqualTo(AccountStatus.PENDING_PASSWORD);
        assertThat(account.passwordHash()).isNull();
        assertThat(accounts.findByEmail("carlos@org.test")).contains(account);
    }

    @Test
    void technicianIsCreatedPendingWithoutAClient() {
        // Testa: que um técnico criado pela administração fica pendente e sem cliente associado.
        // Como: cria a conta TECHNICIAN "sofia@example.com" sem clientId, ou seja, com cliente nulo.
        // Espera: papel TECHNICIAN, clientId nulo e estado PENDING_PASSWORD.
        var account= service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThat(account.role()).isEqualTo(Role.TECHNICIAN);
        assertThat(account.clientId()).isNull();
        assertThat(account.status()).isEqualTo(AccountStatus.PENDING_PASSWORD);
    }

    @Test
    void theNewUserGetsOneEmailWithALinkAndTheTokenIsStoredOnlyHashed() {
        // Testa: que o novo utilizador recebe um email com o link de definição de password, guardado só em hash.
        // Como: cria um técnico, lê o token do corpo do email simulado e procura-o em claro e pelo hash TokenHash.of.
        // Espera: link http://app.test/set-password?token= no corpo, token em claro ausente e hash com validade de 24 horas.
        var account= service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThat(mailer.sent()).singleElement().satisfies(email -> {
            assertThat(email.to()).isEqualTo("sofia@example.com");
            assertThat(email.body()).contains("http://app.test/set-password?token=");
            var token= MutableClock.tokenIn(email);
            assertThat(tokens.findByTokenHash(token)).isEmpty();
            assertThat(tokens.findByTokenHash(TokenHash.of(token))).hasValueSatisfying(stored -> {
                assertThat(stored.accountId()).isEqualTo(account.id());
                assertThat(stored.expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(24)));
                assertThat(stored.used()).isFalse();
            });
        });
    }

    @Test
    void eachAccountGetsItsOwnToken() {
        // Testa: que cada conta criada recebe um token de definição de password diferente.
        // Como: cria dois técnicos, "a@example.com" e "b@example.com", e compara os tokens dos dois emails.
        // Espera: os dois tokens são diferentes entre si.
        service.createStaffAccount("A", "a@example.com", Role.TECHNICIAN, null);
        service.createStaffAccount("B", "b@example.com", Role.TECHNICIAN, null);

        assertThat(MutableClock.tokenIn(mailer.sent().get(0))).isNotEqualTo(MutableClock.tokenIn(mailer.sent().get(1)));
    }

    @Test
    void clientManagerNeedsAClientThatExists() {
        // Testa: que um gestor de cliente exige um cliente existente e, sem ele, falha sem gravar nada.
        // Como: tenta criar CLIENT_MANAGER sem cliente e com "zzz", recusado pelo mock, e confirma o estado.
        // Espera: InvalidStaffAccountException sem cliente, UnknownClientException com "zzz", sem conta e sem emails.
        assertThatThrownBy(() -> service.createStaffAccount("Carlos", "c@example.com", Role.CLIENT_MANAGER, null))
                .isInstanceOf(InvalidStaffAccountException.class);
        assertThatThrownBy(() -> service.createStaffAccount("Carlos", "c@example.com", Role.CLIENT_MANAGER, "zzz"))
                .isInstanceOf(UnknownClientException.class);

        assertThat(accounts.findByEmail("c@example.com")).isEmpty();
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void technicianCannotBelongToAClient() {
        // Testa: que um técnico não pode ficar associado a um cliente.
        // Como: tenta criar um TECHNICIAN com o cliente de demonstração e confirma que o email não ficou registado.
        // Espera: InvalidStaffAccountException e nenhuma conta com esse email.
        assertThatThrownBy(() -> service.createStaffAccount("Sofia", "s@example.com", Role.TECHNICIAN, Fixtures.DEMO_CLIENT))
                .isInstanceOf(InvalidStaffAccountException.class);

        assertThat(accounts.findByEmail("s@example.com")).isEmpty();
    }

    @Test
    void onlyClientManagersAndTechniciansCanBeCreatedHere() {
        // Testa: que a administração só cria contas de gestor de cliente ou técnico, recusando USER e ADMIN.
        // Como: repete para cada papel do array {USER, ADMIN} a criação com o email "x@example.com" e sem cliente.
        // Espera: InvalidStaffAccountException em cada tentativa e nenhuma conta com esse email.
        for (var role : new Role[] {Role.USER, Role.ADMIN}) {
            assertThatThrownBy(() -> service.createStaffAccount("X", "x@example.com", role, null))
                    .isInstanceOf(InvalidStaffAccountException.class);
        }
        assertThat(accounts.findByEmail("x@example.com")).isEmpty();
    }

    @Test
    void alreadyRegisteredEmailIsRefusedAndNoEmailIsSent() {
        // Testa: que um email já registado é recusado, mesmo com maiúsculas, e não envia outro email.
        // Como: cria um técnico com sofia@example.com e depois tenta criar outro com SOFIA@example.com.
        // Espera: EmailAlreadyRegisteredException e apenas um email enviado no total.
        service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThatThrownBy(() -> service.createStaffAccount("Other", "SOFIA@example.com", Role.TECHNICIAN, null))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        assertThat(mailer.sent()).hasSize(1);
    }

    @Test
    void deactivatingAnActiveAccountMarksItDeactivated() {
        // Testa: que desativar uma conta ativa a marca como DEACTIVATED e a grava.
        // Como: insere diretamente uma conta ACTIVE de técnico e chama deactivate com o autor "admin".
        // Espera: estado DEACTIVATED no resultado e o repositório devolve essa mesma conta.
        var id= Fixtures.uuid();
        accounts.add(new Account(id, "Sofia", "sofia@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));

        var updated= service.deactivate(id, "admin");

        assertThat(updated.status()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(accounts.findById(id)).contains(updated);
    }

    @Test
    void aPendingAccountCanBeDeactivatedAndDeactivatingTwiceIsHarmless() {
        // Testa: que uma conta pendente pode ser desativada e que desativar duas vezes não dá erro.
        // Como: cria um técnico pendente e chama deactivate duas vezes seguidas com o autor "admin".
        // Espera: as duas chamadas devolvem estado DEACTIVATED.
        var pending= service.createStaffAccount("Sofia", "sofia@example.com", Role.TECHNICIAN, null);

        assertThat(service.deactivate(pending.id(), "admin").status()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(service.deactivate(pending.id(), "admin").status()).isEqualTo(AccountStatus.DEACTIVATED);
    }

    @Test
    void unknownAccountCannotBeDeactivated() {
        // Testa: que desativar uma conta inexistente falha com AccountNotFoundException.
        // Como: chama deactivate com o id "nope" e o autor "admin".
        // Espera: AccountNotFoundException.
        assertThatThrownBy(() -> service.deactivate("nope", "admin")).isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void anAdminCannotDeactivateTheirOwnAccount() {
        // Testa: que um administrador não consegue desativar a própria conta.
        // Como: insere uma conta ADMIN ativa e chama deactivate usando o email dessa mesma conta como autor.
        // Espera: SelfDeactivationException e a conta continua ACTIVE.
        var id= Fixtures.uuid();
        accounts.add(new Account(id, "Admin", "self-admin@example.com", "hash", Role.ADMIN, null, AccountStatus.ACTIVE));

        assertThatThrownBy(() -> service.deactivate(id, "self-admin@example.com")).isInstanceOf(SelfDeactivationException.class);

        assertThat(accounts.findById(id).orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void accountsCanBeListedWhole() {
        // Testa: que a administração vê todas as contas quando não escolhe um papel.
        // Como: cria um técnico e um gestor de cliente e pede a lista sem papel.
        // Espera: as duas contas novas aparecem na lista.
        var technician= service.createStaffAccount("List Tech", "list-tech@example.com", Role.TECHNICIAN, null);
        var manager= service.createStaffAccount("List Manager", "list-manager@example.com", Role.CLIENT_MANAGER, Fixtures.DEMO_CLIENT);

        assertThat(service.accounts(null)).contains(technician, manager);
    }

    @Test
    void accountsCanBeListedByRole() {
        // Testa: que a lista de contas pode ficar só com um papel.
        // Como: cria um técnico e um gestor de cliente e pede a lista do papel TECHNICIAN.
        // Espera: o técnico aparece, o gestor não, e todas as contas da lista são técnicos.
        var technician= service.createStaffAccount("Role Tech", "role-tech@example.com", Role.TECHNICIAN, null);
        var manager= service.createStaffAccount("Role Manager", "role-manager@example.com", Role.CLIENT_MANAGER, Fixtures.DEMO_CLIENT);

        var listed= service.accounts(Role.TECHNICIAN);

        assertThat(listed).contains(technician).doesNotContain(manager);
        assertThat(listed).allSatisfy(account -> assertThat(account.role()).isEqualTo(Role.TECHNICIAN));
    }
}
