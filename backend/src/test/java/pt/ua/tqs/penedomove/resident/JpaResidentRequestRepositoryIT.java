package pt.ua.tqs.penedomove.resident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ua.tqs.penedomove.testdata.Fixtures.DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.OTHER_DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;

@SpringBootTest
@Transactional
class JpaResidentRequestRepositoryIT {

    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");

    @Autowired
    private ResidentRequestRepository repository;

    @Autowired
    private AccountRepository accounts;

    private String u1;
    private String u2;

    @BeforeEach
    void setUp() {
        u1= uuid();
        u2= uuid();
        accounts.add(new Account(u1, "U1", "rr-u1@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        accounts.add(new Account(u2, "U2", "rr-u2@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
    }

    @Test
    void addedRequestIsFoundByIdAndReplaceUpdatesIt() {
        // Testa: que um pedido de residente guardado é encontrado pelo id e que o replace o atualiza.
        // Como: insere um pedido PENDING do u1 em DEMO_CLIENT, substitui-o por APPROVED no mesmo id e consulta na base de dados.
        // Espera: findById devolve o pedido APPROVED para o id e vazio para o id "not-a-uuid".
        var id= uuid();

        repository.add(new ResidentRequest(id, u1, DEMO_CLIENT, ResidentStatus.PENDING, T));
        repository.replace(new ResidentRequest(id, u1, DEMO_CLIENT, ResidentStatus.APPROVED, T));

        assertThat(repository.findById(id)).contains(new ResidentRequest(id, u1, DEMO_CLIENT, ResidentStatus.APPROVED, T));
        assertThat(repository.findById("not-a-uuid")).isEmpty();
    }

    @Test
    void requestsAreFoundByAccountAndByClient() {
        // Testa: que os pedidos de residente podem ser pesquisados por conta e por cliente.
        // Como: insere três pedidos, dois do u1 (DEMO_CLIENT e OTHER_DEMO_CLIENT) e um do u2 em DEMO_CLIENT, na base de dados.
        // Espera: findByAccountId(u1) devolve r1 e r2; findByClientId(DEMO_CLIENT) contém r1 e r3 e não contém r2.
        var r1= new ResidentRequest(uuid(), u1, DEMO_CLIENT, ResidentStatus.PENDING, T);
        var r2= new ResidentRequest(uuid(), u1, OTHER_DEMO_CLIENT, ResidentStatus.PENDING, T);
        var r3= new ResidentRequest(uuid(), u2, DEMO_CLIENT, ResidentStatus.PENDING, T);
        repository.add(r1);
        repository.add(r2);
        repository.add(r3);

        assertThat(repository.findByAccountId(u1)).containsExactlyInAnyOrder(r1, r2);
        assertThat(repository.findByClientId(DEMO_CLIENT)).contains(r1, r3).doesNotContain(r2);
    }

    @Test
    void databaseRefusesASecondOpenRequestForTheSameClient() {
        // Testa: que a base de dados recusa um segundo pedido em aberto do mesmo utilizador para o mesmo cliente.
        // Como: insere um pedido PENDING do u1 em DEMO_CLIENT e tenta inserir outro igual, deixando atuar o índice único parcial.
        // Espera: a segunda inserção lança DataIntegrityViolationException.
        repository.add(new ResidentRequest(uuid(), u1, DEMO_CLIENT, ResidentStatus.PENDING, T));

        assertThatThrownBy(() -> repository.add(new ResidentRequest(uuid(), u1, DEMO_CLIENT, ResidentStatus.PENDING, T)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
