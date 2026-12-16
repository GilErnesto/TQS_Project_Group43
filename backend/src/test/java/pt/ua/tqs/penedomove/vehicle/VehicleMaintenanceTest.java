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
import org.junit.jupiter.params.provider.CsvSource;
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
        maintenance= new VehicleMaintenance(registry, events::add, 20);
    }

    private static RegisteredVehicle vehicle(VehicleState state) {
        return vehicle(state, 80);
    }

    private static RegisteredVehicle vehicle(VehicleState state, int battery) {
        return new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Riese 3", "c1", "HUB-01", state, battery, NOW);
    }

    @ParameterizedTest
    @CsvSource({"20, AVAILABLE", "80, AVAILABLE", "19, UNAVAILABLE", "0, UNAVAILABLE"})
    void repairedVehicleReturnsToServiceByItsBattery(int battery, VehicleState expected) {
        // Testa: US10.4 AC2 e BR14, ao fechar o ticket o veículo volta a AVAILABLE, salvo bateria abaixo do mínimo (20%).
        // Como: EB-001 em MAINTENANCE com 20, 80, 19 e 0% de bateria.
        // Espera: devolve o estado novo, grava-o e regista MAINTENANCE para esse estado, no HUB-01, causa TICKET, pela Sofia.
        var next= maintenance.returnToService(vehicle(VehicleState.MAINTENANCE, battery), SOFIA, NOW);

        assertThat(next).isEqualTo(expected);
        verify(registry).changeState("EB-001", expected, NOW);
        verify(registry).recordChange(
                "EB-001", VehicleState.MAINTENANCE, expected, "HUB-01", SOFIA, StateChangeCause.TICKET, NOW);
        assertThat(events).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"AVAILABLE", "UNAVAILABLE", "RESERVED", "IN_USE", "RETIRED"})
    void vehicleNotInMaintenanceIsLeftAsItIsWhenTheTicketCloses(VehicleState state) {
        // Testa: um veículo que já saiu de MAINTENANCE (por exemplo retirado pelo admin) não muda ao fechar o ticket.
        // Como: EB-001 em cada um dos outros estados.
        // Espera: devolve o estado em que está; nenhuma chamada a changeState nem a recordChange.
        var next= maintenance.returnToService(vehicle(state), SOFIA, NOW);

        assertThat(next).isEqualTo(state);
        verify(registry, never()).changeState(any(), any(), any());
        verify(registry, never()).recordChange(any(), any(), any(), any(), any(), any(), any());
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

    @Test
    void vehicleInATripGoesToMaintenanceWhenTheRiderReportsAFault() {
        // Testa: o utilizador reporta a avaria durante a viagem, como a telemetria faz, o veículo passa a MAINTENANCE sem sair da viagem.
        // Como: EB-001 IN_USE, sem hub, putInMaintenanceDuringTrip pela Rita.
        // Espera: changeState para MAINTENANCE e recordChange de IN_USE para MAINTENANCE, causa TICKET, pela Rita; nenhum evento.
        var riding= new RegisteredVehicle("EB-001", VehicleType.E_BIKE, "Riese 3", "c1", null, VehicleState.IN_USE, 80, NOW);

        maintenance.putInMaintenanceDuringTrip(riding, "rita@penedomove.pt", NOW);

        verify(registry).changeState("EB-001", VehicleState.MAINTENANCE, NOW);
        verify(registry).recordChange(
                "EB-001", VehicleState.IN_USE, VehicleState.MAINTENANCE, null, "rita@penedomove.pt", StateChangeCause.TICKET, NOW);
        assertThat(events).isEmpty();
    }

    @Test
    void duringATripAVehicleAlreadyInMaintenanceIsLeftAsItIs() {
        // Testa: a telemetria já pôs o veículo em MAINTENANCE durante a viagem.
        // Como: EB-001 MAINTENANCE, putInMaintenanceDuringTrip.
        // Espera: nenhuma chamada a changeState nem a recordChange.
        maintenance.putInMaintenanceDuringTrip(vehicle(VehicleState.MAINTENANCE), "rita@penedomove.pt", NOW);

        verify(registry, never()).changeState(any(), any(), any());
        verify(registry, never()).recordChange(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void duringATripARetiredVehicleIsStillRefused() {
        // Testa: a guarda continua para um veículo fora da frota.
        // Como: EB-001 RETIRED, putInMaintenanceDuringTrip.
        // Espera: IllegalStateException e nada gravado.
        assertThatThrownBy(() -> maintenance.putInMaintenanceDuringTrip(vehicle(VehicleState.RETIRED), SOFIA, NOW))
                .isInstanceOf(IllegalStateException.class);
        verify(registry, never()).changeState(any(), any(), any());
    }
}
