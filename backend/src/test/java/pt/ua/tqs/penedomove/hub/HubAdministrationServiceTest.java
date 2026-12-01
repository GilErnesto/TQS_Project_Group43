package pt.ua.tqs.penedomove.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;

class HubAdministrationServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final String ADMIN= "rui@penedomove.pt";
    private static final Location CENTRE= new Location(40.6405, -8.6538);
    private static final HubTerms TERMS= new HubTerms("Centro", CENTRE, 4);
    private static final NewHub NEW= new NewHub("hub-02", "c1", "Centro", CENTRE, 4);
    private static final Hub HUB= new Hub("HUB-02", "c1", "Centro", CENTRE, 4, 2);

    private HubRepository hubs;
    private HubChangeRepository changes;
    private ClientRepository clients;
    private HubAdministrationService service;

    @BeforeEach
    void setUp() {
        hubs= mock(HubRepository.class);
        changes= mock(HubChangeRepository.class);
        clients= mock(ClientRepository.class);
        service= new HubAdministrationService(hubs, changes, clients, Clock.fixed(NOW, ZoneOffset.UTC));
        given(clients.findById("c1")).willReturn(Optional.of(new Client("c1", "Penedo", ClientType.MUNICIPALITY)));
        given(hubs.find("HUB-02")).willReturn(Optional.of(HUB));
        given(hubs.lock("HUB-02")).willReturn(Optional.of(HUB));
    }

    @Test
    void creatingStoresTheHubWithAnUppercaseCodeAndRecordsIt() {
        assertThat(service.create(ADMIN, NEW)).isEqualTo(HUB);

        verify(hubs).add("HUB-02", "c1", TERMS);
        verify(changes).add(new HubChange("HUB-02", HubChangeAction.CREATED, null, TERMS, ADMIN, NOW));
    }

    @Test
    void takenCodeIsRefusedEvenWhenTheOldHubWasRemoved() {
        given(hubs.codeTaken("HUB-02")).willReturn(true);

        assertThatThrownBy(() -> service.create(ADMIN, NEW)).isInstanceOf(HubCodeTakenException.class);
        verify(hubs, never()).add(any(), any(), any());
    }

    @Test
    void concurrentDuplicateCodeIsAlsoRefused() {
        willThrow(new DuplicateKeyException("hub_code_key")).given(hubs).add(any(), any(), any());

        assertThatThrownBy(() -> service.create(ADMIN, NEW)).isInstanceOf(HubCodeTakenException.class);
    }

    @Test
    void hubNeedsAnExistingClient() {
        var orphan= new NewHub("HUB-03", "gone", "Centro", CENTRE, 4);

        assertThatThrownBy(() -> service.create(ADMIN, orphan))
                .isInstanceOf(InvalidHubException.class)
                .hasMessage("Unknown client");
    }

    @Test
    void listsAndShowsActiveHubs() {
        given(hubs.findAll("c1")).willReturn(List.of(HUB));

        assertThat(service.hubs("c1")).containsExactly(HUB);
        assertThat(service.hub("hub-02")).isEqualTo(HUB);
        assertThatThrownBy(() -> service.hub("HUB-404")).isInstanceOf(HubNotFoundException.class);
    }

    @Test
    void updatingChangesTheTermsAndRecordsBeforeAndAfter() {
        var enlarged= new HubTerms("Centro Norte", CENTRE, 6);
        var after= new Hub("HUB-02", "c1", "Centro Norte", CENTRE, 6, 2);
        given(hubs.find("HUB-02")).willReturn(Optional.of(after));

        assertThat(service.update(ADMIN, "hub-02", enlarged)).isEqualTo(after);

        verify(hubs).update("HUB-02", enlarged);
        verify(changes).add(new HubChange("HUB-02", HubChangeAction.UPDATED, TERMS, enlarged, ADMIN, NOW));
    }

    @Test
    void capacityCannotDropBelowTheVehiclesAtTheHub() {
        assertThatThrownBy(() -> service.update(ADMIN, "HUB-02", new HubTerms("Centro", CENTRE, 1)))
                .isInstanceOf(CapacityBelowVehiclesException.class);
        verify(hubs, never()).update(any(), any());
    }

    @Test
    void capacityEqualToTheVehiclesIsAllowed() {
        service.update(ADMIN, "HUB-02", new HubTerms("Centro", CENTRE, 2));

        verify(hubs).update("HUB-02", new HubTerms("Centro", CENTRE, 2));
    }

    @Test
    void updatingAnUnknownOrRemovedHubIsNotFound() {
        assertThatThrownBy(() -> service.update(ADMIN, "HUB-404", TERMS)).isInstanceOf(HubNotFoundException.class);
    }

    @Test
    void removingMarksTheHubAndRecordsIt() {
        service.remove(ADMIN, "hub-02");

        verify(hubs).markRemoved("HUB-02", NOW);
        verify(changes).add(new HubChange("HUB-02", HubChangeAction.REMOVED, TERMS, null, ADMIN, NOW));
    }

    @Test
    void hubInUseCannotBeRemoved() {
        given(hubs.inUse("HUB-02")).willReturn(true);

        assertThatThrownBy(() -> service.remove(ADMIN, "HUB-02")).isInstanceOf(HubInUseException.class);
        verify(hubs, never()).markRemoved(any(), any());
    }

    @Test
    void removingAnUnknownHubIsNotFound() {
        assertThatThrownBy(() -> service.remove(ADMIN, "HUB-404")).isInstanceOf(HubNotFoundException.class);
    }

    @Test
    void historyCanBeFilteredByHubWhateverTheCase() {
        var change= new HubChange("HUB-02", HubChangeAction.CREATED, null, TERMS, ADMIN, NOW);
        given(changes.list("HUB-02")).willReturn(List.of(change));

        assertThat(service.changes("hub-02")).containsExactly(change);
        assertThat(service.changes(null)).isEmpty();
    }
}
