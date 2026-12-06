package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VehicleUseTest {

    private static final Instant NOW= Instant.parse("2026-12-06T10:00:00Z");

    private VehicleRegistry registry;
    private VehiclePermissionRepository permissions;
    private VehicleUse use;

    @BeforeEach
    void setUp() {
        registry= mock(VehicleRegistry.class);
        permissions= mock(VehiclePermissionRepository.class);
        use= new VehicleUse(registry, permissions, 20);
    }

    private static RegisteredVehicle vehicle(VehicleState state, int battery) {
        return new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Bike", "c1", "HUB-01", state, battery, NOW);
    }

    @Test
    void lockingUsesTheCodeInUpperCase() {
        // Testa: o código do veículo não depende de maiúsculas.
        // Como: pedir "eb-001".
        // Espera: o registo é bloqueado com "EB-001".
        var vehicle= vehicle(VehicleState.AVAILABLE, 80);
        given(registry.lock("EB-001")).willReturn(Optional.of(vehicle));

        assertThat(use.lock("eb-001")).contains(vehicle);
        assertThat(use.minimumBattery()).isEqualTo(20);
    }

    @Test
    void reservingAnAvailableVehicleRecordsTheBookingAsTheCause() {
        // Testa: reservar muda o estado e guarda o histórico.
        // Como: EB-001 AVAILABLE reservado pela Emma.
        // Espera: estado RESERVED e uma mudança AVAILABLE -> RESERVED com causa BOOKING, autor e hub.
        use.reserve(vehicle(VehicleState.AVAILABLE, 80), "emma@example.com", NOW);

        verify(registry).changeState("EB-001", VehicleState.RESERVED, NOW);
        verify(registry).recordChange("EB-001", VehicleState.AVAILABLE, VehicleState.RESERVED, "HUB-01",
                "emma@example.com", StateChangeCause.BOOKING, NOW);
    }

    @Test
    void onlyAnAvailableVehicleCanBeReserved() {
        // Testa: proteção contra reservar um veículo que não está disponível.
        // Como: EB-001 IN_USE.
        // Espera: erro e nada muda.
        assertThatThrownBy(() -> use.reserve(vehicle(VehicleState.IN_USE, 80), "emma@example.com", NOW))
                .isInstanceOf(IllegalStateException.class);
        verify(registry, never()).changeState(any(), any(), any());
    }

    @Test
    void aReleasedVehicleIsAvailableAgain() {
        // Testa: a reserva acabou sem viagem.
        // Como: EB-001 RESERVED com 80%.
        // Espera: volta a AVAILABLE, com causa BOOKING e sem autor.
        use.release(vehicle(VehicleState.RESERVED, 80), NOW);

        verify(registry).changeState("EB-001", VehicleState.AVAILABLE, NOW);
        verify(registry).recordChange("EB-001", VehicleState.RESERVED, VehicleState.AVAILABLE, "HUB-01", null,
                StateChangeCause.BOOKING, NOW);
    }

    @Test
    void aReleasedVehicleWithALowBatteryIsUnavailable() {
        // Testa: a bateria desceu durante a reserva.
        // Como: EB-001 RESERVED com 10%, mínimo 20%.
        // Espera: fica UNAVAILABLE.
        use.release(vehicle(VehicleState.RESERVED, 10), NOW);

        verify(registry).changeState("EB-001", VehicleState.UNAVAILABLE, NOW);
    }

    @Test
    void aVehicleThatIsNoLongerReservedIsNotReleased() {
        // Testa: o veículo entrou em manutenção durante a reserva.
        // Como: EB-001 MAINTENANCE.
        // Espera: nada muda.
        use.release(vehicle(VehicleState.MAINTENANCE, 80), NOW);

        verify(registry, never()).changeState(any(), any(), any());
    }

    @Test
    void permissionsComeFromTheClientOfTheVehicle() {
        // Testa: US8.6, o tipo tem de ser permitido ao perfil pelo cliente do veículo.
        // Como: o cliente c1 só deixa turistas usar e-scooters.
        // Espera: a e-bike não é permitida a turistas.
        given(permissions.permittedTypes("c1", UserProfile.TOURIST)).willReturn(Set.of(VehicleType.E_SCOOTER));

        assertThat(use.permitted(vehicle(VehicleState.AVAILABLE, 80), UserProfile.TOURIST)).isFalse();
    }
}
