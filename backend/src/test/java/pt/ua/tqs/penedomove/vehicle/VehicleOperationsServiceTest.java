package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry.HubSlot;

class VehicleOperationsServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final String ADMIN= "rui@penedomove.pt";

    private VehicleRegistry registry;
    private VehicleOperationsService service;

    @BeforeEach
    void setUp() {
        registry= mock(VehicleRegistry.class);
        service= new VehicleOperationsService(registry, Clock.fixed(NOW, ZoneOffset.UTC), 20);
    }

    private static RegisteredVehicle vehicle(VehicleState state, int battery) {
        return new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Riese 3", "c1", "HUB-01", state, battery, NOW);
    }

    private void current(VehicleState state, int battery) {
        given(registry.lock("EB-001")).willReturn(Optional.of(vehicle(state, battery)));
        given(registry.find("EB-001")).willReturn(Optional.of(vehicle(state, battery)));
    }

    @Test
    void allowedChangeIsStoredAndRecordedWithItsAuthor() {
        current(VehicleState.AVAILABLE, 80);

        service.changeState(ADMIN, "eb-001", VehicleState.MAINTENANCE);

        verify(registry).changeState("EB-001", VehicleState.MAINTENANCE, NOW);
        verify(registry).recordManualChange("EB-001", VehicleState.AVAILABLE, VehicleState.MAINTENANCE, "HUB-01", ADMIN, NOW);
    }

    @Test
    void backToServiceWithLowBatteryIsStoredAsUnavailable() {
        current(VehicleState.MAINTENANCE, 5);

        service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE);

        verify(registry).changeState("EB-001", VehicleState.UNAVAILABLE, NOW);
        verify(registry).recordManualChange("EB-001", VehicleState.MAINTENANCE, VehicleState.UNAVAILABLE, "HUB-01", ADMIN, NOW);
    }

    @Test
    void refusedChangeStoresNothing() {
        current(VehicleState.RETIRED, 80);

        assertThatThrownBy(() -> service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE))
                .isInstanceOf(TransitionNotAllowedException.class);
        verify(registry, never()).changeState(any(), any(), any());
        verify(registry, never()).recordManualChange(any(), any(), any(), any(), any(), any());
    }

    @Test
    void retiringIsAChangeToRetired() {
        current(VehicleState.UNAVAILABLE, 80);

        service.retire(ADMIN, "EB-001");

        verify(registry).changeState("EB-001", VehicleState.RETIRED, NOW);
    }

    @Test
    void unknownVehicleIsNotFound() {
        assertThatThrownBy(() -> service.changeState(ADMIN, "NOPE-1", VehicleState.RETIRED))
                .isInstanceOf(VehicleNotFoundException.class);
        assertThatThrownBy(() -> service.move(ADMIN, "NOPE-1", "HUB-02")).isInstanceOf(VehicleNotFoundException.class);
        assertThatThrownBy(() -> service.history("NOPE-1")).isInstanceOf(VehicleNotFoundException.class);
    }

    @Test
    void movingToAHubOfTheSameClientKeepsTheStateAndRecordsTheNewHub() {
        current(VehicleState.AVAILABLE, 80);
        given(registry.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 3, 2)));

        service.move(ADMIN, "EB-001", "HUB-02");

        verify(registry).moveTo("EB-001", "HUB-02", "c1");
        verify(registry).recordManualChange("EB-001", VehicleState.AVAILABLE, VehicleState.AVAILABLE, "HUB-02", ADMIN, NOW);
    }

    @Test
    void movingToAHubOfAnotherClientTransfersTheVehicle() {
        current(VehicleState.MAINTENANCE, 80);
        given(registry.lockHub("HUB-09")).willReturn(Optional.of(new HubSlot("HUB-09", "c2", 3, 0)));

        service.move(ADMIN, "EB-001", "HUB-09");

        verify(registry).moveTo("EB-001", "HUB-09", "c2");
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"RESERVED", "IN_USE", "RETIRED"})
    void reservedInUseOrRetiredVehicleCannotBeMoved(VehicleState state) {
        current(state, 80);
        given(registry.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 3, 0)));

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "HUB-02")).isInstanceOf(VehicleNotMovableException.class);
        verify(registry, never()).moveTo(any(), any(), any());
    }

    @Test
    void fullHubRefusesTheMove() {
        current(VehicleState.AVAILABLE, 80);
        given(registry.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 3, 3)));

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "HUB-02")).isInstanceOf(HubFullException.class);
    }

    @Test
    void movingToTheSameHubIsRefused() {
        current(VehicleState.AVAILABLE, 80);
        given(registry.lockHub("HUB-01")).willReturn(Optional.of(new HubSlot("HUB-01", "c1", 3, 1)));

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "hub-01")).isInstanceOf(VehicleNotMovableException.class);
    }

    @Test
    void unknownOrRemovedHubIsABadRequest() {
        current(VehicleState.AVAILABLE, 80);

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "HUB-99"))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("Unknown hub");
    }

    @Test
    void historyOfAKnownVehicle() {
        current(VehicleState.AVAILABLE, 80);
        var entry= new VehicleHistoryEntry(VehicleState.AVAILABLE, VehicleState.MAINTENANCE, "HUB-01", StateChangeCause.MANUAL,
                ADMIN, NOW);
        given(registry.history("EB-001")).willReturn(List.of(entry));

        assertThat(service.history("eb-001")).containsExactly(entry);
    }
}
