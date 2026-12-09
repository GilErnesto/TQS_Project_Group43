package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class RepairMapServiceTest {

    private static final Instant READ_AT= Instant.parse("2026-12-08T10:00:00Z");
    private static final TicketView BRAKE_TICKET= new TicketView("t1", "EB-001", "HUB-01", "Penedo", "BRAKE",
            Severity.BLOCKING, TicketStatus.OPEN, Instant.parse("2026-12-08T09:00:00Z"),
            Instant.parse("2026-12-09T09:00:00Z"), 300, Urgency.ON_TRACK, null);

    private VehiclesInMaintenance vehicles;
    private TicketBoardService board;
    private RepairMapService map;

    @BeforeEach
    void setUp() {
        vehicles= mock(VehiclesInMaintenance.class);
        board= mock(TicketBoardService.class);
        map= new RepairMapService(vehicles, board);
    }

    @Test
    void aVehicleWithAnOpenTicketShowsTheTicketAndItsFault() {
        // Testa: vehicles() junta o ticket aberto ao veículo com o mesmo código.
        // Como: EB-001 em manutenção com alerta MOTOR e um ticket aberto BRAKE.
        // Espera: o veículo traz o ticket e a avaria do ticket (BRAKE), não a do alerta.
        given(vehicles.all()).willReturn(List.of(
                new VehicleInMaintenance("EB-001", VehicleType.E_BIKE, "HUB-01", 40.6, -8.6, READ_AT, "MOTOR")));
        given(board.open(EnumSet.noneOf(Urgency.class))).willReturn(List.of(BRAKE_TICKET));

        assertThat(map.vehicles()).containsExactly(
                new VehicleToRepair("EB-001", VehicleType.E_BIKE, "HUB-01", 40.6, -8.6, READ_AT, "BRAKE", BRAKE_TICKET));
    }

    @Test
    void aVehicleWithoutATicketShowsTheFaultOfItsAlert() {
        // Testa: vehicles() para um veículo avariado ainda sem ticket.
        // Como: ES-002 em manutenção com alerta GPS; o único ticket aberto é de outro veículo.
        // Espera: ticket nulo e avaria GPS.
        given(vehicles.all()).willReturn(List.of(
                new VehicleInMaintenance("ES-002", VehicleType.E_SCOOTER, null, 40.6, -8.6, READ_AT, "GPS")));
        given(board.open(EnumSet.noneOf(Urgency.class))).willReturn(List.of(BRAKE_TICKET));

        assertThat(map.vehicles()).containsExactly(
                new VehicleToRepair("ES-002", VehicleType.E_SCOOTER, null, 40.6, -8.6, READ_AT, "GPS", null));
    }

    @Test
    void noVehiclesInMaintenanceGiveAnEmptyMap() {
        // Testa: vehicles() sem veículos em manutenção.
        // Como: o port devolve uma lista vazia.
        // Espera: lista vazia.
        given(vehicles.all()).willReturn(List.of());
        given(board.open(EnumSet.noneOf(Urgency.class))).willReturn(List.of(BRAKE_TICKET));

        assertThat(map.vehicles()).isEmpty();
    }
}
