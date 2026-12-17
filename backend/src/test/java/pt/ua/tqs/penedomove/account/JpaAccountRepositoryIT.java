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
        // Testa: que uma conta gravada pode ser encontrada pelo email e pelo id.
        // Como: adiciona uma conta USER com "repo-emma@example.com" e pesquisa-a pelos dois campos.
        // Espera: add devolve true e as duas pesquisas devolvem a mesma conta.
        var account= account(uuid(), "repo-emma@example.com", Role.USER, null);

        assertThat(repository.add(account)).isTrue();

        assertThat(repository.findByEmail("repo-emma@example.com")).contains(account);
        assertThat(repository.findById(account.id())).contains(account);
    }

    @Test
    void secondAccountWithTheSameEmailIsRefused() {
        // Testa: que o repositório recusa uma segunda conta com um email já existente.
        // Como: adiciona uma conta com "repo-dup@example.com" e tenta adicionar outra com o mesmo email.
        // Espera: add devolve false e o email continua associado à primeira conta.
        var first= account(uuid(), "repo-dup@example.com", Role.USER, null);
        repository.add(first);

        assertThat(repository.add(account(uuid(), "repo-dup@example.com", Role.USER, null))).isFalse();
        assertThat(repository.findByEmail("repo-dup@example.com")).contains(first);
    }

    @Test
    void unknownOrMalformedIdsAreNotFound() {
        // Testa: que ids e emails inexistentes, e ids mal formados, não devolvem conta.
        // Como: pesquisa um uuid novo, o texto "not-a-uuid" por id e por clientId, e o email "nobody@example.com".
        // Espera: todas as pesquisas devolvem vazio, sem lançar exceção.
        assertThat(repository.findById(uuid())).isEmpty();
        assertThat(repository.findById("not-a-uuid")).isEmpty();
        assertThat(repository.findByEmail("nobody@example.com")).isEmpty();
        assertThat(repository.findByClientId("not-a-uuid")).isEmpty();
    }

    @Test
    void replaceUpdatesTheStoredAccount() {
        // Testa: que replace atualiza a conta gravada com novo papel e novo estado.
        // Como: adiciona uma conta USER ativa e substitui-a, com o mesmo id, por uma versão ADMIN e DEACTIVATED.
        // Espera: a pesquisa pelo id devolve a conta promovida.
        var account= account(uuid(), "repo-promote@example.com", Role.USER, null);
        repository.add(account);
        var promoted= new Account(account.id(), "Emma", account.email(), "hash", Role.ADMIN, null, AccountStatus.DEACTIVATED);

        repository.replace(promoted);

        assertThat(repository.findById(account.id())).contains(promoted);
    }

    @Test
    void findByClientIdReturnsOnlyThatOrganisationsAccounts() {
        // Testa: que a pesquisa por cliente devolve só as contas dessa organização.
        // Como: adiciona duas contas de DEMO_CLIENT e uma de OTHER_DEMO_CLIENT, e pesquisa por DEMO_CLIENT.
        // Espera: as duas contas de DEMO_CLIENT são devolvidas e todas têm esse clientId.
        var a1= account(uuid(), "repo-a1@example.com", Role.CLIENT_MANAGER, DEMO_CLIENT);
        var a2= account(uuid(), "repo-a2@example.com", Role.CLIENT_MANAGER, DEMO_CLIENT);
        repository.add(a1);
        repository.add(a2);
        repository.add(account(uuid(), "repo-b1@example.com", Role.CLIENT_MANAGER, OTHER_DEMO_CLIENT));

        assertThat(repository.findByClientId(DEMO_CLIENT)).contains(a1, a2)
                .allSatisfy(found -> assertThat(found.clientId()).isEqualTo(DEMO_CLIENT));
    }

    @Test
    void pendingAccountWithoutPasswordIsStored() {
        // Testa: que uma conta pendente sem password pode ser gravada e lida.
        // Como: adiciona um técnico com hash nulo e estado PENDING_PASSWORD e pesquisa-o pelo id.
        // Espera: a pesquisa devolve exatamente essa conta.
        var pending= new Account(uuid(), "Sofia", "repo-pending@example.com", null, Role.TECHNICIAN, null,
                AccountStatus.PENDING_PASSWORD);

        repository.add(pending);

        assertThat(repository.findById(pending.id())).contains(pending);
    }

    @Test
    void allAccountsAreListedByNameThenEmail() {
        // Testa: que a lista de todas as contas vem ordenada pelo nome e, no mesmo nome, pelo email.
        // Como: adiciona três contas, duas com o nome "Zita List" e emails b e a, e uma "Abel List"; lê a lista toda.
        // Espera: as três aparecem, com Abel antes das duas Zita e o email a antes do b.
        var zitaB= new Account(uuid(), "Zita List", "repo-list-b@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE);
        var zitaA= new Account(uuid(), "Zita List", "repo-list-a@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE);
        var abel= new Account(uuid(), "Abel List", "repo-list-c@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE);
        repository.add(zitaB);
        repository.add(zitaA);
        repository.add(abel);

        var listed= repository.findAll();

        assertThat(listed).containsSubsequence(abel, zitaA, zitaB);
    }
}
