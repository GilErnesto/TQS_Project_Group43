package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class VehicleMaintenanceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final String SOFIA= "sofia@penedomove.pt";

    private VehicleRegistry registry;
    private List<Object> events;
    private VehicleMaintenance maintenance;

    @BeforeEach
    void setUp() {
        registry= mock(VehicleRegistry.class);
        events= new ArrayList<>();
        maintenance= new VehicleMaintenance(registry, events::add);
    }

    private static RegisteredVehicle vehicle(VehicleState state) {
        return new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Riese 3", "c1", "HUB-01", state, 80, NOW);
    }

    @Test
    void lockFindsTheVehicleByItsCodeInUpperCase() {
        // Testa: lock normaliza o código e bloqueia o veículo no registo.
        // Como: o registry conhece EB-001; lock("eb-001").
        // Espera: devolve EB-001; um código desconhecido devolve vazio.
        given(registry.lock("EB-001")).willReturn(Optional.of(vehicle(VehicleState.AVAILABLE)));

        assertThat(maintenance.lock("eb-001")).contains(vehicle(VehicleState.AVAILABLE));
        assertThat(maintenance.lock("NOPE")).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"AVAILABLE", "UNAVAILABLE"})
    void vehicleGoesToMaintenanceAndTheTicketIsTheCause(VehicleState state) {
        // Testa: putInMaintenance muda o estado e regista a causa TICKET com o técnico como autor.
        // Como: EB-001 AVAILABLE ou UNAVAILABLE no HUB-01.
        // Espera: changeState para MAINTENANCE e recordChange de state para MAINTENANCE no HUB-01, TICKET, por Sofia; nenhum evento.
        maintenance.putInMaintenance(vehicle(state), SOFIA, NOW);

        verify(registry).changeState("EB-001", VehicleState.MAINTENANCE, NOW);
        verify(registry).recordChange(
                "EB-001", state, VehicleState.MAINTENANCE, "HUB-01", SOFIA, StateChangeCause.TICKET, NOW);
        assertThat(events).isEmpty();
    }

    @Test
    void reservedVehicleGoesToMaintenanceAndTheReservationIsAtRisk() {
        // Testa: decisão do PO, um veículo RESERVED passa para manutenção e publica ReservationAtRisk, como a telemetria.
        // Como: EB-001 RESERVED.
        // Espera: estado MAINTENANCE gravado e o evento ReservationAtRisk("EB-001") publicado.
        maintenance.putInMaintenance(vehicle(VehicleState.RESERVED), SOFIA, NOW);

        verify(registry).changeState("EB-001", VehicleState.MAINTENANCE, NOW);
        assertThat(events).containsExactly(new ReservationAtRisk("EB-001"));
    }

    @Test
    void vehicleAlreadyInMaintenanceIsLeftAsItIs() {
        // Testa: um veículo que a telemetria já pôs em MAINTENANCE não muda nem ganha linha no histórico.
        // Como: EB-001 MAINTENANCE.
        // Espera: nenhuma chamada a changeState nem a recordChange.
        maintenance.putInMaintenance(vehicle(VehicleState.MAINTENANCE), SOFIA, NOW);

        verify(registry, never()).changeState(any(), any(), any());
        verify(registry, never()).recordChange(any(), any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"IN_USE", "RETIRED"})
    void vehicleInUseOrRetiredIsNeverPutInMaintenanceHere(VehicleState state) {
        // Testa: a guarda de segurança, mesmo que quem chama se esqueça de recusar estes estados.
        // Como: EB-001 IN_USE ou RETIRED.
        // Espera: IllegalStateException e nada gravado.
        assertThatThrownBy(() -> maintenance.putInMaintenance(vehicle(state), SOFIA, NOW))
                .isInstanceOf(IllegalStateException.class);
        verify(registry, never()).changeState(any(), any(), any());
    }
}
