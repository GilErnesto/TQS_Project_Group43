package pt.ua.tqs.penedomove.resident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;

class ResidentServiceTest {

    private static final Instant NOW= Instant.parse("2026-11-29T10:00:00Z");

    private InMemoryResidentRequestRepository repository;
    private ResidentService service;

    @BeforeEach
    void setUp() {
        repository= new InMemoryResidentRequestRepository();
        var clients= Mockito.mock(ClientRepository.class);
        given(clients.findById("A")).willReturn(Optional.of(new Client("A", "Alpha")));
        given(clients.findById("B")).willReturn(Optional.of(new Client("B", "Beta")));
        given(clients.findById("zzz")).willReturn(Optional.empty());
        service= new ResidentService(repository, clients, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void requestCreatesAPendingRequestForAnExistingClient() {
        var request= service.request("u1", "A");

        assertThat(request.id()).isNotBlank();
        assertThat(request.accountId()).isEqualTo("u1");
        assertThat(request.clientId()).isEqualTo("A");
        assertThat(request.status()).isEqualTo(ResidentStatus.PENDING);
        assertThat(request.requestedAt()).isEqualTo(NOW);
        assertThat(repository.findById(request.id())).contains(request);
    }

    @Test
    void requestForAnUnknownClientIsRefusedAndNothingIsSaved() {
        assertThatThrownBy(() -> service.request("u1", "zzz"))
                .isInstanceOf(UnknownClientException.class)
                .hasMessageContaining("zzz");

        assertThat(repository.findByAccountId("u1")).isEmpty();
    }

    @Test
    void requireClientAcceptsKnownAndRejectsUnknownClients() {
        service.requireClient("A");

        assertThatThrownBy(() -> service.requireClient("zzz")).isInstanceOf(UnknownClientException.class);
    }

    @Test
    void secondRequestWhilePendingOrApprovedIsRefused() {
        var first= service.request("u1", "A");

        assertThatThrownBy(() -> service.request("u1", "A")).isInstanceOf(ResidentRequestExistsException.class);

        service.approve("A", first.id());
        assertThatThrownBy(() -> service.request("u1", "A")).isInstanceOf(ResidentRequestExistsException.class);
        assertThat(service.requestsOf("u1")).hasSize(1);
    }

    @Test
    void afterARejectionTheUserCanRequestAgain() {
        var first= service.request("u1", "A");
        service.reject("A", first.id());

        var second= service.request("u1", "A");

        assertThat(second.status()).isEqualTo(ResidentStatus.PENDING);
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(service.requestsOf("u1")).hasSize(2);
    }

    @Test
    void theSameUserMayRequestStatusForAnotherClient() {
        service.request("u1", "A");

        assertThat(service.request("u1", "B").clientId()).isEqualTo("B");
    }

    @Test
    void onlyAnApprovedRequestMakesAResidentOfThatClient() {
        var pending= service.request("u1", "A");
        assertThat(service.isApprovedResident("u1", "A")).isFalse();

        service.approve("A", pending.id());
        assertThat(service.isApprovedResident("u1", "A")).isTrue();
        assertThat(service.isApprovedResident("u1", "B")).isFalse();
        assertThat(service.isApprovedResident("u2", "A")).isFalse();
    }

    @Test
    void rejectedRequestDoesNotMakeAResident() {
        var request= service.request("u1", "A");

        service.reject("A", request.id());

        assertThat(service.isApprovedResident("u1", "A")).isFalse();
    }

    @Test
    void approvedClientsAndApprovedAccountsAreListed() {
        var a1= service.request("u1", "A");
        var b1= service.request("u1", "B");
        var a2= service.request("u2", "A");
        service.approve("A", a1.id());
        service.approve("B", b1.id());
        service.reject("A", a2.id());

        assertThat(service.approvedClientIds("u1")).containsExactlyInAnyOrder("A", "B");
        assertThat(service.approvedClientIds("u2")).isEmpty();
        assertThat(service.approvedAccountIds("A")).containsExactly("u1");
    }

    @Test
    void requestsForAClientListOnlyItsOwnRequests() {
        var a1= service.request("u1", "A");
        service.request("u1", "B");

        assertThat(service.requestsFor("A")).containsExactly(a1);
    }

    @Test
    void approveAndRejectSetTheStatus() {
        var r1= service.request("u1", "A");
        var r2= service.request("u2", "A");

        assertThat(service.approve("A", r1.id()).status()).isEqualTo(ResidentStatus.APPROVED);
        assertThat(service.reject("A", r2.id()).status()).isEqualTo(ResidentStatus.REJECTED);
        assertThat(repository.findById(r1.id()).orElseThrow().status()).isEqualTo(ResidentStatus.APPROVED);
    }

    @Test
    void anotherClientsOrUnknownRequestIsNotFound() {
        var request= service.request("u1", "A");

        assertThatThrownBy(() -> service.approve("B", request.id())).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThatThrownBy(() -> service.reject("B", request.id())).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThatThrownBy(() -> service.approve("A", "zzz")).isInstanceOf(ResidentRequestNotFoundException.class);
        assertThat(repository.findById(request.id()).orElseThrow().status()).isEqualTo(ResidentStatus.PENDING);
    }

    @Test
    void aDecidedRequestCannotBeDecidedAgain() {
        var approved= service.request("u1", "A");
        var rejected= service.request("u2", "A");
        service.approve("A", approved.id());
        service.reject("A", rejected.id());

        assertThatThrownBy(() -> service.reject("A", approved.id())).isInstanceOf(ResidentRequestAlreadyDecidedException.class);
        assertThatThrownBy(() -> service.approve("A", rejected.id())).isInstanceOf(ResidentRequestAlreadyDecidedException.class);
        assertThat(service.isApprovedResident("u1", "A")).isTrue();
        assertThat(service.isApprovedResident("u2", "A")).isFalse();
    }
}
