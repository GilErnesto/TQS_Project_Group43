package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleMaintenance;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class TicketClosingServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-06T10:00:00.123456789Z");
    private static final Instant NOW_MICROS= Instant.parse("2026-12-06T10:00:00.123456Z");
    private static final String TICKET= "t1";
    private static final String SOFIA_EMAIL= "sofia@penedomove.pt";
    private static final StaffMember SOFIA= new StaffMember("sofia-id", "Sofia", true, true);
    private static final RegisteredVehicle VEHICLE= new RegisteredVehicle(
            "EB-001", VehicleType.E_BIKE, "Riese 3", "c1", "HUB-01", VehicleState.MAINTENANCE, 80, NOW);
    private static final CloseTicketRequest REQUEST= new CloseTicketRequest("Replaced the brake pads", "Worn out by use");

    private TicketRepository tickets;
    private Technicians technicians;
    private VehicleMaintenance vehicles;
    private RiderTrips trips;
    private TicketClosingService service;

    @BeforeEach
    void setUp() {
        tickets= mock(TicketRepository.class);
        technicians= mock(Technicians.class);
        vehicles= mock(VehicleMaintenance.class);
        var clock= mock(Clock.class);
        given(clock.instant()).willReturn(NOW);
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        trips= mock(RiderTrips.class);
        service= new TicketClosingService(tickets, technicians, vehicles, trips, clock);
        given(technicians.findByEmail(SOFIA_EMAIL)).willReturn(Optional.of(SOFIA));
        given(vehicles.lock("EB-001")).willReturn(Optional.of(VEHICLE));
        given(vehicles.returnToService(VEHICLE, SOFIA_EMAIL, NOW_MICROS)).willReturn(VehicleState.AVAILABLE);
        current(TicketStatus.ASSIGNED, SOFIA.id(), NOW.plus(Duration.ofHours(2)));
    }

    private void current(TicketStatus status, String assigneeId, Instant deadline) {
        given(tickets.lock(TICKET)).willReturn(Optional.of(new LockedTicket(TICKET, status, assigneeId)));
        given(tickets.find(TICKET)).willReturn(Optional.of(new MaintenanceTicket(
                TICKET, "EB-001", "HUB-01", "BRAKE", Severity.BLOCKING, status, NOW.minus(Duration.ofHours(20)), deadline)));
    }

    private void assertRefused(CloseTicketRequest request, HttpStatus status, String message) {
        assertThatThrownBy(() -> service.close(TICKET, SOFIA_EMAIL, request))
                .isInstanceOf(TicketException.class)
                .hasMessage(message)
                .extracting(e -> ((TicketException) e).status())
                .isEqualTo(status);
        verify(tickets, never()).close(any(), any(), any(), any(), anyBoolean());
        verify(vehicles, never()).returnToService(any(), any(), any());
    }

    @Test
    void assignedTechnicianClosesTheTicketAndTheVehicleReturnsToService() {
        // Testa: US10.4 AC1 e AC2, a técnica atribuída fecha o ticket depois da reparação.
        // Como: t1 ASSIGNED à Sofia com prazo daqui a 2 horas; o veículo EB-001 está em MAINTENANCE; relógio com nanossegundos.
        // Espera: o veículo volta ao serviço antes de gravar o fecho; grava notas, causa e hora em microssegundos; a resposta mostra tudo.
        var closed= service.close(TICKET, SOFIA_EMAIL, REQUEST);

        var order= inOrder(vehicles, tickets);
        order.verify(vehicles).returnToService(VEHICLE, SOFIA_EMAIL, NOW_MICROS);
        order.verify(tickets).close(TICKET, "Replaced the brake pads", "Worn out by use", NOW_MICROS, true);
        assertThat(closed).isEqualTo(new ClosedTicket(TICKET, "EB-001", TicketStatus.CLOSED, NOW_MICROS,
                NOW.plus(Duration.ofHours(2)), true, "Replaced the brake pads", "Worn out by use", VehicleState.AVAILABLE));
    }

    @Test
    void theAnswerShowsTheStateTheVehicleEndedIn() {
        // Testa: AC2, a bateria baixa deixa o veículo UNAVAILABLE e a resposta di-lo.
        // Como: o VehicleMaintenance devolve UNAVAILABLE.
        // Espera: vehicleState UNAVAILABLE na resposta e o ticket fica fechado na mesma.
        given(vehicles.returnToService(VEHICLE, SOFIA_EMAIL, NOW_MICROS)).willReturn(VehicleState.UNAVAILABLE);

        var closed= service.close(TICKET, SOFIA_EMAIL, REQUEST);

        assertThat(closed.vehicleState()).isEqualTo(VehicleState.UNAVAILABLE);
        verify(tickets).close(TICKET, "Replaced the brake pads", "Worn out by use", NOW_MICROS, true);
    }

    @Test
    void textsAreStrippedBeforeTheyAreStored() {
        // Testa: espaços à volta das notas e da causa não são gravados.
        // Como: pedido com espaços à volta dos dois textos.
        // Espera: o repositório recebe os textos sem espaços.
        service.close(TICKET, SOFIA_EMAIL, new CloseTicketRequest("  Replaced pads  ", "\tMisuse\n"));

        verify(tickets).close(TICKET, "Replaced pads", "Misuse", NOW_MICROS, true);
    }

    @Test
    void closingBeforeTheDeadlineIsWithinTheSla() {
        // Testa: AC3, fechar antes do prazo.
        // Como: prazo 1 segundo depois do relógio.
        // Espera: closedWithinSla true.
        current(TicketStatus.ASSIGNED, SOFIA.id(), NOW_MICROS.plusSeconds(1));

        assertThat(service.close(TICKET, SOFIA_EMAIL, REQUEST).closedWithinSla()).isTrue();
    }

    @Test
    void closingExactlyAtTheDeadlineIsWithinTheSla() {
        // Testa: AC3, o prazo vale até ao próprio instante, como no KPI da US2.2 (closed_at <= sla_deadline).
        // Como: prazo igual à hora do relógio em microssegundos.
        // Espera: closedWithinSla true.
        current(TicketStatus.ASSIGNED, SOFIA.id(), NOW_MICROS);

        assertThat(service.close(TICKET, SOFIA_EMAIL, REQUEST).closedWithinSla()).isTrue();
    }

    @Test
    void closingAfterTheDeadlineIsNotWithinTheSla() {
        // Testa: AC3, fechar depois do prazo.
        // Como: prazo 1 microssegundo antes da hora do relógio.
        // Espera: closedWithinSla false, gravado no repositório e na resposta; o fecho não é recusado.
        current(TicketStatus.ASSIGNED, SOFIA.id(), NOW_MICROS.minus(Duration.ofNanos(1000)));

        var closed= service.close(TICKET, SOFIA_EMAIL, REQUEST);

        assertThat(closed.closedWithinSla()).isFalse();
        verify(tickets).close(TICKET, "Replaced the brake pads", "Worn out by use", NOW_MICROS, false);
    }

    @Test
    void vehicleStillInATripIsRefusedWith409() {
        // Testa: BR10, o veículo de uma viagem em curso não volta ao serviço.
        // Como: a avaria foi reportada durante a viagem e o EB-001 ainda está a ser usado; a Sofia tenta fechar t1.
        // Espera: 409 a pedir para fechar depois da viagem; o ticket fica por fechar e o veículo não é tocado.
        given(trips.vehicleInTrip("EB-001")).willReturn(true);

        assertRefused(REQUEST, HttpStatus.CONFLICT, "The vehicle is still in a trip. Close the ticket after the trip ends.");
    }

    @Test
    void ticketNobodyTookIsRefusedWith409() {
        // Testa: só se fecha um ticket que um técnico tomou.
        // Como: t1 OPEN, sem técnico.
        // Espera: 409 "The ticket must be taken before it is closed." e nada é gravado.
        current(TicketStatus.OPEN, null, NOW.plus(Duration.ofHours(2)));

        assertRefused(REQUEST, HttpStatus.CONFLICT, "The ticket must be taken before it is closed.");
    }

    @Test
    void ticketOfAnotherTechnicianIsRefusedWith409() {
        // Testa: só o técnico atribuído fecha o ticket.
        // Como: t1 ASSIGNED ao Bruno; a Sofia tenta fechá-lo.
        // Espera: 409 "The ticket is assigned to another technician." e nada é gravado.
        current(TicketStatus.ASSIGNED, "bruno-id", NOW.plus(Duration.ofHours(2)));

        assertRefused(REQUEST, HttpStatus.CONFLICT, "The ticket is assigned to another technician.");
    }

    @Test
    void closedTicketIsRefusedWith409() {
        // Testa: fechar duas vezes.
        // Como: t1 já CLOSED.
        // Espera: 409 "The ticket is already closed." e o veículo não é tocado.
        current(TicketStatus.CLOSED, SOFIA.id(), NOW.plus(Duration.ofHours(2)));

        assertRefused(REQUEST, HttpStatus.CONFLICT, "The ticket is already closed.");
    }

    @Test
    void unknownTicketIsRefusedWith404() {
        // Testa: um ticket que não existe.
        // Como: o repositório não encontra t1.
        // Espera: 404 "Ticket not found" e nada é gravado.
        given(tickets.lock(TICKET)).willReturn(Optional.empty());

        assertRefused(REQUEST, HttpStatus.NOT_FOUND, "Ticket not found");
    }

    @Test
    void emailWithoutAnAccountIsRefusedWith400() {
        // Testa: o email da sessão não corresponde a nenhuma conta.
        // Como: findByEmail devolve vazio.
        // Espera: 400 "Technician not found." e nada é gravado.
        given(technicians.findByEmail(SOFIA_EMAIL)).willReturn(Optional.empty());

        assertRefused(REQUEST, HttpStatus.BAD_REQUEST, "Technician not found.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"   ", "\n"})
    void repairNotesAreRequired(String notes) {
        // Testa: AC1, o que foi reparado é obrigatório.
        // Como: notas nulas, vazias ou só com espaços.
        // Espera: 400 "What was repaired is required." antes de qualquer leitura da base de dados.
        assertRefused(new CloseTicketRequest(notes, "Worn out by use"), HttpStatus.BAD_REQUEST,
                "What was repaired is required.");
        verifyNoInteractions(tickets, vehicles);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings= {"   ", "\n"})
    void causeOfTheDamageIsRequired(String cause) {
        // Testa: AC1, a causa do dano é obrigatória.
        // Como: causa nula, vazia ou só com espaços.
        // Espera: 400 "The cause of the damage is required." antes de qualquer leitura da base de dados.
        assertRefused(new CloseTicketRequest("Replaced the brake pads", cause), HttpStatus.BAD_REQUEST,
                "The cause of the damage is required.");
        verifyNoInteractions(tickets, vehicles);
    }
}
