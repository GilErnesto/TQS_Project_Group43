package pt.ua.tqs.penedomove.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

class ClientAdministrationServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final String ADMIN= "rui@penedomove.pt";
    private static final ClientTerms TERMS= new ClientTerms(
            "Junta de Cacia", ClientType.PARISH_COUNCIL, new BigDecimal("95"), new BigDecimal("90"), new BigDecimal("10"));
    private static final ClientTerms NEW_TERMS= new ClientTerms(
            "Junta de Cacia", ClientType.PARISH_COUNCIL, new BigDecimal("97"), new BigDecimal("90"), new BigDecimal("12"));
    private static final ClientDetails EXISTING= ClientDetails.of("c1", TERMS);

    private ClientRepository clients;
    private ClientChangeRepository changes;
    private ApplicationEventPublisher events;
    private ClientAdministrationService service;

    @BeforeEach
    void setUp() {
        clients= mock(ClientRepository.class);
        changes= mock(ClientChangeRepository.class);
        events= mock(ApplicationEventPublisher.class);
        service= new ClientAdministrationService(clients, changes, events, Clock.fixed(NOW, ZoneOffset.UTC));
        given(clients.findDetails("c1")).willReturn(Optional.of(EXISTING));
        given(clients.findDetails("ghost")).willReturn(Optional.empty());
    }

    @Test
    void registeringStoresTheClientAndRecordsItsCreation() {
        var created= service.register(ADMIN, TERMS);

        assertThat(created.terms()).isEqualTo(TERMS);
        assertThat(created.id()).isNotBlank();
        verify(clients).register(created);
        verify(changes).add(new ClientChange(created.id(), ClientChangeAction.CREATED, null, TERMS, ADMIN, NOW));
    }

    @Test
    void registeringATakenNameIsRefused() {
        given(clients.nameTaken("Junta de Cacia", null)).willReturn(true);

        assertThatThrownBy(() -> service.register(ADMIN, TERMS)).isInstanceOf(ClientNameTakenException.class);
        verify(clients, never()).register(any());
        verify(changes, never()).add(any());
    }

    @Test
    void nameTakenByAConcurrentRegistrationIsAlsoRefused() {
        willThrow(new DataIntegrityViolationException("client_name_active_idx")).given(clients).register(any());

        assertThatThrownBy(() -> service.register(ADMIN, TERMS)).isInstanceOf(ClientNameTakenException.class);
    }

    @Test
    void listsAndShowsActiveClients() {
        given(clients.findAllDetails()).willReturn(List.of(EXISTING));

        assertThat(service.clients()).containsExactly(EXISTING);
        assertThat(service.client("c1")).isEqualTo(EXISTING);
        assertThatThrownBy(() -> service.client("ghost")).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void updatingReplacesTheTermsAndRecordsBeforeAndAfter() {
        var updated= service.update(ADMIN, "c1", NEW_TERMS);

        assertThat(updated).isEqualTo(ClientDetails.of("c1", NEW_TERMS));
        verify(clients).replace(updated);
        verify(changes).add(new ClientChange("c1", ClientChangeAction.UPDATED, TERMS, NEW_TERMS, ADMIN, NOW));
    }

    @Test
    void updatingMayKeepTheSameNameButNotTakeAnotherClients() {
        given(clients.nameTaken("Junta de Eixo", "c1")).willReturn(true);
        var renamed= new ClientTerms("Junta de Eixo", ClientType.PARISH_COUNCIL, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);

        assertThatThrownBy(() -> service.update(ADMIN, "c1", renamed)).isInstanceOf(ClientNameTakenException.class);
        verify(clients, never()).replace(any());
    }

    @Test
    void updatingAnUnknownOrRemovedClientIsNotFound() {
        assertThatThrownBy(() -> service.update(ADMIN, "ghost", NEW_TERMS)).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void removingMarksTheClientRecordsItAndAnnouncesIt() {
        service.remove(ADMIN, "c1");

        verify(clients).markRemoved("c1", NOW);
        verify(changes).add(new ClientChange("c1", ClientChangeAction.REMOVED, TERMS, null, ADMIN, NOW));
        verify(events).publishEvent(new ClientRemoved("c1"));
    }

    @Test
    void clientInUseCannotBeRemoved() {
        given(clients.inUse("c1")).willReturn(true);

        assertThatThrownBy(() -> service.remove(ADMIN, "c1")).isInstanceOf(ClientInUseException.class);
        verify(clients, never()).markRemoved(any(), any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void removingAnUnknownOrRemovedClientIsNotFound() {
        assertThatThrownBy(() -> service.remove(ADMIN, "ghost")).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void historyCanBeFilteredByClient() {
        var change= new ClientChange("c1", ClientChangeAction.CREATED, null, TERMS, ADMIN, NOW);
        given(changes.list("c1")).willReturn(List.of(change));

        assertThat(service.changes("c1")).containsExactly(change);
    }

    @Test
    void percentagesAreKeptWithTwoDecimals() {
        var captor= ArgumentCaptor.forClass(ClientDetails.class);

        service.register(ADMIN, TERMS);

        verify(clients).register(captor.capture());
        assertThat(captor.getValue().commissionPct()).isEqualByComparingTo("10").hasToString("10.00");
    }
}
