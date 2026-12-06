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
    private OpenTickets openTickets;
    private VehicleOperationsService service;

    @BeforeEach
    void setUp() {
        registry= mock(VehicleRegistry.class);
        openTickets= mock(OpenTickets.class);
        service= new VehicleOperationsService(registry, openTickets, Clock.fixed(NOW, ZoneOffset.UTC), 20);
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
        // Testa: que uma mudança permitida é guardada e registada com o autor e o instante do relógio fixo.
        // Como: o registry mock devolve o EB-001 AVAILABLE com bateria 80 e changeState pede MAINTENANCE ao admin.
        // Espera: changeState grava MAINTENANCE em NOW e recordManualChange regista AVAILABLE para MAINTENANCE no HUB-01.
        current(VehicleState.AVAILABLE, 80);

        service.changeState(ADMIN, "eb-001", VehicleState.MAINTENANCE);

        verify(registry).changeState("EB-001", VehicleState.MAINTENANCE, NOW);
        verify(registry).recordManualChange("EB-001", VehicleState.AVAILABLE, VehicleState.MAINTENANCE, "HUB-01", ADMIN, NOW);
    }

    @Test
    void backToServiceWithLowBatteryIsStoredAsUnavailable() {
        // Testa: que um veículo em manutenção com bateria 5 é guardado como UNAVAILABLE ao pedir AVAILABLE.
        // Como: o registry mock devolve o veículo em MAINTENANCE com bateria 5, com mínimo 20, e pede AVAILABLE.
        // Espera: changeState grava UNAVAILABLE e recordManualChange regista MAINTENANCE para UNAVAILABLE.
        current(VehicleState.MAINTENANCE, 5);

        service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE);

        verify(registry).changeState("EB-001", VehicleState.UNAVAILABLE, NOW);
        verify(registry).recordManualChange("EB-001", VehicleState.MAINTENANCE, VehicleState.UNAVAILABLE, "HUB-01", ADMIN, NOW);
    }

    @Test
    void refusedChangeStoresNothing() {
        // Testa: que uma mudança recusada não grava nada nem no estado nem no histórico.
        // Como: o registry mock devolve o EB-001 RETIRED e changeState pede AVAILABLE.
        // Espera: TransitionNotAllowedException e nenhuma chamada a changeState nem a recordManualChange.
        current(VehicleState.RETIRED, 80);

        assertThatThrownBy(() -> service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE))
                .isInstanceOf(TransitionNotAllowedException.class);
        verify(registry, never()).changeState(any(), any(), any());
        verify(registry, never()).recordManualChange(any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"AVAILABLE", "RETIRED"})
    void vehicleWithAnOpenTicketCannotLeaveMaintenance(VehicleState target) {
        // Testa: AC4 da US10.1, enquanto há ticket aberto nenhuma operação manual tira o veículo de MAINTENANCE.
        // Como: EB-001 em MAINTENANCE com bateria 80 e ticket aberto; o admin pede AVAILABLE e depois RETIRED.
        // Espera: VehicleUnderRepairException e nada gravado nem no estado nem no histórico.
        current(VehicleState.MAINTENANCE, 80);
        given(openTickets.hasOpenTicket("EB-001")).willReturn(true);

        assertThatThrownBy(() -> service.changeState(ADMIN, "EB-001", target))
                .isInstanceOf(VehicleUnderRepairException.class)
                .hasMessage("The vehicle has an open maintenance ticket and stays in maintenance until the ticket is closed.");
        verify(registry, never()).changeState(any(), any(), any());
        verify(registry, never()).recordManualChange(any(), any(), any(), any(), any(), any());
    }

    @Test
    void vehicleWithAnOpenTicketCannotBeRetired() {
        // Testa: que o atalho retire também respeita o ticket aberto.
        // Como: EB-001 em MAINTENANCE com ticket aberto; o admin chama retire.
        // Espera: VehicleUnderRepairException e nada gravado.
        current(VehicleState.MAINTENANCE, 80);
        given(openTickets.hasOpenTicket("EB-001")).willReturn(true);

        assertThatThrownBy(() -> service.retire(ADMIN, "EB-001")).isInstanceOf(VehicleUnderRepairException.class);
        verify(registry, never()).changeState(any(), any(), any());
    }

    @Test
    void vehicleInMaintenanceWithoutTicketCanStillLeaveByHand() {
        // Testa: que o bloqueio só existe com ticket aberto (o comportamento anterior mantém-se sem ticket).
        // Como: EB-001 em MAINTENANCE com bateria 80 e sem ticket aberto; o admin pede AVAILABLE.
        // Espera: changeState grava AVAILABLE.
        current(VehicleState.MAINTENANCE, 80);
        given(openTickets.hasOpenTicket("EB-001")).willReturn(false);

        service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE);

        verify(registry).changeState("EB-001", VehicleState.AVAILABLE, NOW);
    }

    @Test
    void retiringIsAChangeToRetired() {
        // Testa: que retire grava o estado RETIRED com o instante atual do relógio fixo.
        // Como: o registry mock devolve o EB-001 UNAVAILABLE com bateria 80 e o admin chama service.retire.
        // Espera: registry.changeState recebe EB-001, RETIRED e NOW.
        current(VehicleState.UNAVAILABLE, 80);

        service.retire(ADMIN, "EB-001");

        verify(registry).changeState("EB-001", VehicleState.RETIRED, NOW);
    }

    @Test
    void unknownVehicleIsNotFound() {
        // Testa: que changeState, move e history lançam VehicleNotFoundException para um código inexistente.
        // Como: o registry mock não tem resposta para NOPE-1, logo Optional vazio; chama as três operações.
        // Espera: as três chamadas lançam VehicleNotFoundException.
        assertThatThrownBy(() -> service.changeState(ADMIN, "NOPE-1", VehicleState.RETIRED))
                .isInstanceOf(VehicleNotFoundException.class);
        assertThatThrownBy(() -> service.move(ADMIN, "NOPE-1", "HUB-02")).isInstanceOf(VehicleNotFoundException.class);
        assertThatThrownBy(() -> service.history("NOPE-1")).isInstanceOf(VehicleNotFoundException.class);
    }

    @Test
    void movingToAHubOfTheSameClientKeepsTheStateAndRecordsTheNewHub() {
        // Testa: que mover para um hub do mesmo cliente mantém o estado e regista o novo hub.
        // Como: veículo AVAILABLE no HUB-01 e HUB-02 do cliente c1 com capacidade 3 e 2 veículos; chama move.
        // Espera: moveTo recebe EB-001, HUB-02 e c1, e recordManualChange regista AVAILABLE para AVAILABLE no HUB-02.
        current(VehicleState.AVAILABLE, 80);
        given(registry.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 3, 2)));

        service.move(ADMIN, "EB-001", "HUB-02");

        verify(registry).moveTo("EB-001", "HUB-02", "c1");
        verify(registry).recordManualChange("EB-001", VehicleState.AVAILABLE, VehicleState.AVAILABLE, "HUB-02", ADMIN, NOW);
    }

    @Test
    void movingToAHubOfAnotherClientTransfersTheVehicle() {
        // Testa: que mover para um hub de outro cliente transfere o veículo para esse cliente.
        // Como: veículo MAINTENANCE com bateria 80 e HUB-09 do cliente c2, com capacidade 3 e 0 veículos; chama move.
        // Espera: moveTo recebe EB-001, HUB-09 e c2.
        current(VehicleState.MAINTENANCE, 80);
        given(registry.lockHub("HUB-09")).willReturn(Optional.of(new HubSlot("HUB-09", "c2", 3, 0)));

        service.move(ADMIN, "EB-001", "HUB-09");

        verify(registry).moveTo("EB-001", "HUB-09", "c2");
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"RESERVED", "IN_USE", "RETIRED"})
    void reservedInUseOrRetiredVehicleCannotBeMoved(VehicleState state) {
        // Testa: que veículos RESERVED, IN_USE ou RETIRED não podem ser movidos para outro hub.
        // Como: repete para cada estado da lista EnumSource, com bateria 80 e o HUB-02 com espaço livre; chama move.
        // Espera: VehicleNotMovableException e nenhuma chamada a moveTo.
        current(state, 80);
        given(registry.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 3, 0)));

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "HUB-02")).isInstanceOf(VehicleNotMovableException.class);
        verify(registry, never()).moveTo(any(), any(), any());
    }

    @Test
    void fullHubRefusesTheMove() {
        // Testa: que um movimento para um hub sem espaço livre é recusado.
        // Como: veículo AVAILABLE e HUB-02 com capacidade 3 e 3 veículos; chama move.
        // Espera: HubFullException.
        current(VehicleState.AVAILABLE, 80);
        given(registry.lockHub("HUB-02")).willReturn(Optional.of(new HubSlot("HUB-02", "c1", 3, 3)));

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "HUB-02")).isInstanceOf(HubFullException.class);
    }

    @Test
    void movingToTheSameHubIsRefused() {
        // Testa: que mover um veículo para o hub onde já está é recusado, mesmo com o código em minúsculas.
        // Como: veículo AVAILABLE no HUB-01; chama move com "hub-01" e o registry devolve o HUB-01.
        // Espera: VehicleNotMovableException.
        current(VehicleState.AVAILABLE, 80);
        given(registry.lockHub("HUB-01")).willReturn(Optional.of(new HubSlot("HUB-01", "c1", 3, 1)));

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "hub-01")).isInstanceOf(VehicleNotMovableException.class);
    }

    @Test
    void unknownOrRemovedHubIsABadRequest() {
        // Testa: que um hub desconhecido ou removido dá pedido inválido com a mensagem "Unknown hub".
        // Como: veículo AVAILABLE; o registry não conhece HUB-99 (Optional vazio por omissão); chama move.
        // Espera: InvalidVehicleException com a mensagem "Unknown hub".
        current(VehicleState.AVAILABLE, 80);

        assertThatThrownBy(() -> service.move(ADMIN, "EB-001", "HUB-99"))
                .isInstanceOf(InvalidVehicleException.class)
                .hasMessage("Unknown hub");
    }

    @Test
    void historyOfAKnownVehicle() {
        // Testa: que history devolve o histórico de um veículo conhecido, mesmo com o código em minúsculas.
        // Como: veículo AVAILABLE; o registry devolve uma entrada AVAILABLE para MAINTENANCE feita pelo admin.
        // Espera: a lista contém exatamente essa entrada.
        current(VehicleState.AVAILABLE, 80);
        var entry= new VehicleHistoryEntry(VehicleState.AVAILABLE, VehicleState.MAINTENANCE, "HUB-01", StateChangeCause.MANUAL,
                ADMIN, NOW);
        given(registry.history("EB-001")).willReturn(List.of(entry));

        assertThat(service.history("eb-001")).containsExactly(entry);
    }
}
