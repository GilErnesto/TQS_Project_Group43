package pt.ua.tqs.penedomove.resident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.organisation.ClientRepository;

@SpringBootTest
@Transactional
class ResidentServiceIT {

    private static final Instant NOW= Instant.parse("2026-11-29T10:00:00Z");

    @Autowired
    private ResidentRequestRepository repository;

    @Autowired
    private ClientRepository clients;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private JdbcClient jdbc;

    private ResidentService service;
    private String u1;
    private String u2;
    private String a;
    private String b;

    @BeforeEach
    void setUp() {
        var fixtures= new Fixtures(jdbc);
        a= fixtures.client("Alpha");
        b= fixtures.client("Beta");
        u1= Fixtures.uuid();
        u2= Fixtures.uuid();
        accounts.add(new Account(u1, "U1", "rs-u1@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        accounts.add(new Account(u2, "U2", "rs-u2@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        service= new ResidentService(repository, clients, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void requestCreatesAPendingRequestForAnExistingClient() {
        // Testa: que pedir residência a um cliente existente cria um pedido PENDING com os dados certos.
        // Como: chama service.request(u1, a) com relógio fixo em NOW e confirma o pedido no repositório.
        // Espera: id preenchido, conta u1, cliente a, estado PENDING, requestedAt igual a NOW e pedido gravado.
        var request= service.request(u1, a);

        assertThat(request.id()).isNotBlank();
        assertThat(request.accountId()).isEqualTo(u1);
        assertThat(request.clientId()).isEqualTo(a);
        assertThat(request.status()).isEqualTo(ResidentStatus.PENDING);
        assertThat(request.requestedAt()).isEqualTo(NOW);
        assertThat(repository.findById(request.id())).contains(request);
    }

    @Test
    void requestForAnUnknownClientIsRefusedAndNothingIsSaved() {
        // Testa: que um pedido para cliente desconhecido lança UnknownClientException e não grava nada.
        // Como: chama service.request(u1, "zzz") e depois consulta os pedidos da conta u1 no repositório.
        // Espera: UnknownClientException com "zzz" na mensagem; findByAccountId(u1) vazio.
        assertThatThrownBy(() -> service.request(u1, "zzz"))
                .isInstanceOf(UnknownClientException.class)
                .hasMessageContaining("zzz");

        assertThat(repository.findByAccountId(u1)).isEmpty();
    }

    @Test
    void requireClientAcceptsKnownAndRejectsUnknownClients() {
        // Testa: que requireClient aceita um cliente existente e rejeita um cliente desconhecido.
        // Como: chama requireClient com o id a (existente) e depois com "zzz" (inexistente).
        // Espera: a primeira chamada não lança exceção; a segunda lança UnknownClientException.
        service.requireClient(a);

        assertThatThrownBy(() -> service.requireClient("zzz")).isInstanceOf(UnknownClientException.class);
    }

    @Test
    void secondRequestWhilePendingOrApprovedIsRefused() {
        // Testa: que não se pode fazer um segundo pedido enquanto o primeiro está PENDING ou APPROVED.
        // Como: cria um pedido de u1 para a, tenta outro enquanto PENDING, aprova-o, tenta de novo e conta os pedidos.
        // Espera: as duas tentativas lançam ResidentRequestExistsException e u1 fica com apenas 1 pedido.
        var first= service.request(u1, a);

        assertThatThrownBy(() -> service.request(u1, a)).isInstanceOf(ResidentRequestExistsException.class);

        service.approve(a, first.id());
        assertThatThrownBy(() -> service.request(u1, a)).isInstanceOf(ResidentRequestExistsException.class);
        assertThat(service.requestsOf(u1)).hasSize(1);
    }

    @Test
    void afterARejectionTheUserCanRequestAgain() {
        // Testa: que, depois de uma rejeição, o utilizador pode pedir residência de novo ao mesmo cliente.
        // Como: cria e rejeita um pedido de u1 para a, faz um novo pedido e compara com o primeiro.
        // Espera: o novo pedido fica PENDING, com id diferente do primeiro, e u1 tem 2 pedidos.
        var first= service.request(u1, a);
        service.reject(a, first.id());

        var second= service.request(u1, a);

        assertThat(second.status()).isEqualTo(ResidentStatus.PENDING);
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(service.requestsOf(u1)).hasSize(2);
    }

    @Test
    void theSameUserMayRequestStatusForAnotherClient() {
        // Testa: que o mesmo utilizador pode pedir residência em clientes diferentes.
        // Como: faz um pedido de u1 para o cliente a e outro de u1 para o cliente b.
        // Espera: o segundo pedido tem clientId igual a b.
        service.request(u1, a);

        assertThat(service.request(u1, b).clientId()).isEqualTo(b);
    }

    @Test
    void onlyAnApprovedRequestMakesAResidentOfThatClient() {
        // Testa: que só um pedido aprovado torna o utilizador residente desse cliente e só desse cliente.
        // Como: cria um pedido de u1 para a, verifica a residência, aprova-o e verifica para (u1, b) e para u2.
        // Espera: antes da aprovação isApprovedResident é false; depois é true só para (u1, a).
        var pending= service.request(u1, a);
        assertThat(service.isApprovedResident(u1, a)).isFalse();

        service.approve(a, pending.id());
        assertThat(service.isApprovedResident(u1, a)).isTrue();
        assertThat(service.isApprovedResident(u1, b)).isFalse();
        assertThat(service.isApprovedResident(u2, a)).isFalse();
    }

    @Test
    void rejectedRequestDoesNotMakeAResident() {
        // Testa: que um pedido rejeitado não torna o utilizador residente.
        // Como: cria um pedido de u1 para a, rejeita-o com reject e consulta isApprovedResident.
        // Espera: isApprovedResident(u1, a) devolve false.
        var request= service.request(u1, a);

        service.reject(a, request.id());

        assertThat(service.isApprovedResident(u1, a)).isFalse();
    }

    @Test
    void approvedClientsAndApprovedAccountsAreListed() {
        // Testa: que as listas de clientes aprovados por conta e de contas aprovadas por cliente estão corretas.
        // Como: cria pedidos u1 para a e b e u2 para a, aprova os de u1, rejeita o de u2 e consulta as duas listas.
        // Espera: approvedClientIds(u1) contém a e b; approvedClientIds(u2) vazio; approvedAccountIds(a) só u1.
        var a1= service.request(u1, a);
        var b1= service.request(u1, b);
        var a2= service.request(u2, a);
        service.approve(a, a1.id());
        service.approve(b, b1.id());
        service.reject(a, a2.id());

        assertThat(service.approvedClientIds(u1)).containsExactlyInAnyOrder(a, b);
        assertThat(service.approvedClientIds(u2)).isEmpty();
        assertThat(service.approvedAccountIds(a)).containsExactly(u1);
    }

    @Test
    void requestsForAClientListOnlyItsOwnRequests() {
        // Testa: que a lista de pedidos de um cliente inclui apenas os pedidos feitos a esse cliente.
        // Como: cria um pedido de u1 para a e outro de u1 para b, e lista os pedidos de a com requestsFor.
        // Espera: requestsFor(a) contém apenas o primeiro pedido.
        var a1= service.request(u1, a);
        service.request(u1, b);

        assertThat(service.requestsFor(a)).containsExactly(a1);
    }

    @Test
    void approveAndRejectSetTheStatus() {
        // Testa: que approve e reject mudam o estado do pedido para APPROVED e REJECTED.
        // Como: cria pedidos r1 (u1) e r2 (u2) para a, aprova r1, rejeita r2 e relê r1 do repositório.
        // Espera: approve devolve APPROVED, reject devolve REJECTED e r1 fica APPROVED no repositório.
        var r1= service.request(u1, a);
        var r2= service.request(u2, a);

        assertThat(service.approve(a, r1.id()).status()).isEqualTo(ResidentStatus.APPROVED);
        assertThat(service.reject(a, r2.id()).status()).isEqualTo(ResidentStatus.REJECTED);
        assertThat(repository.findById(r1.id()).orElseThrow().status()).isEqualTo(ResidentStatus.APPROVED);
    }

    @Test
    void anotherClientsOrUnknownRequestIsNotFound() {
        // Testa: que decidir um pedido por outro cliente ou com id desconhecido não o altera.
        // Como: cria um pedido de u1 para a, tenta aprovar e rejeitar com b, tenta aprovar o id "zzz" e relê o estado.
        // Espera: as três tentativas lançam ResidentRequestNotFoundException e o pedido continua PENDING.
        var request= service.request(u1, a);

        assertThatThrownBy(() -> service.approve(b, request.id())).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThatThrownBy(() -> service.reject(b, request.id())).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThatThrownBy(() -> service.approve(a, "zzz")).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThat(repository.findById(request.id()).orElseThrow().status()).isEqualTo(ResidentStatus.PENDING);
    }

    @Test
    void aDecidedRequestCannotBeDecidedAgain() {
        // Testa: que um pedido já decidido não pode voltar a ser decidido.
        // Como: aprova o pedido de u1 e rejeita o de u2 para a, depois tenta rejeitar o aprovado e aprovar o rejeitado.
        // Espera: ambas as tentativas lançam ResidentRequestAlreadyDecidedException; u1 continua residente e u2 não.
        var approved= service.request(u1, a);
        var rejected= service.request(u2, a);
        service.approve(a, approved.id());
        service.reject(a, rejected.id());

        assertThatThrownBy(() -> service.reject(a, approved.id())).isInstanceOf(ResidentRequestAlreadyDecidedException.class);
        assertThatThrownBy(() -> service.approve(a, rejected.id())).isInstanceOf(ResidentRequestAlreadyDecidedException.class);
        assertThat(service.isApprovedResident(u1, a)).isTrue();
        assertThat(service.isApprovedResident(u2, a)).isFalse();
    }
}
