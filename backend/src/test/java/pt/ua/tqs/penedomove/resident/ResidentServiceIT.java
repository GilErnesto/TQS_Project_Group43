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
        assertThatThrownBy(() -> service.request(u1, "zzz"))
                .isInstanceOf(UnknownClientException.class)
                .hasMessageContaining("zzz");

        assertThat(repository.findByAccountId(u1)).isEmpty();
    }

    @Test
    void requireClientAcceptsKnownAndRejectsUnknownClients() {
        service.requireClient(a);

        assertThatThrownBy(() -> service.requireClient("zzz")).isInstanceOf(UnknownClientException.class);
    }

    @Test
    void secondRequestWhilePendingOrApprovedIsRefused() {
        var first= service.request(u1, a);

        assertThatThrownBy(() -> service.request(u1, a)).isInstanceOf(ResidentRequestExistsException.class);

        service.approve(a, first.id());
        assertThatThrownBy(() -> service.request(u1, a)).isInstanceOf(ResidentRequestExistsException.class);
        assertThat(service.requestsOf(u1)).hasSize(1);
    }

    @Test
    void afterARejectionTheUserCanRequestAgain() {
        var first= service.request(u1, a);
        service.reject(a, first.id());

        var second= service.request(u1, a);

        assertThat(second.status()).isEqualTo(ResidentStatus.PENDING);
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(service.requestsOf(u1)).hasSize(2);
    }

    @Test
    void theSameUserMayRequestStatusForAnotherClient() {
        service.request(u1, a);

        assertThat(service.request(u1, b).clientId()).isEqualTo(b);
    }

    @Test
    void onlyAnApprovedRequestMakesAResidentOfThatClient() {
        var pending= service.request(u1, a);
        assertThat(service.isApprovedResident(u1, a)).isFalse();

        service.approve(a, pending.id());
        assertThat(service.isApprovedResident(u1, a)).isTrue();
        assertThat(service.isApprovedResident(u1, b)).isFalse();
        assertThat(service.isApprovedResident(u2, a)).isFalse();
    }

    @Test
    void rejectedRequestDoesNotMakeAResident() {
        var request= service.request(u1, a);

        service.reject(a, request.id());

        assertThat(service.isApprovedResident(u1, a)).isFalse();
    }

    @Test
    void approvedClientsAndApprovedAccountsAreListed() {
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
        var a1= service.request(u1, a);
        service.request(u1, b);

        assertThat(service.requestsFor(a)).containsExactly(a1);
    }

    @Test
    void approveAndRejectSetTheStatus() {
        var r1= service.request(u1, a);
        var r2= service.request(u2, a);

        assertThat(service.approve(a, r1.id()).status()).isEqualTo(ResidentStatus.APPROVED);
        assertThat(service.reject(a, r2.id()).status()).isEqualTo(ResidentStatus.REJECTED);
        assertThat(repository.findById(r1.id()).orElseThrow().status()).isEqualTo(ResidentStatus.APPROVED);
    }

    @Test
    void anotherClientsOrUnknownRequestIsNotFound() {
        var request= service.request(u1, a);

        assertThatThrownBy(() -> service.approve(b, request.id())).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThatThrownBy(() -> service.reject(b, request.id())).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThatThrownBy(() -> service.approve(a, "zzz")).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThat(repository.findById(request.id()).orElseThrow().status()).isEqualTo(ResidentStatus.PENDING);
    }

    @Test
    void aDecidedRequestCannotBeDecidedAgain() {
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
