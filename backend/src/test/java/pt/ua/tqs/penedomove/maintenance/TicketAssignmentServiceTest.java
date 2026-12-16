package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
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
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

class TicketAssignmentServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-06T10:00:00.123456789Z");
    private static final Instant NOW_MICROS= Instant.parse("2026-12-06T10:00:00.123456Z");
    private static final String RUI= "rui@penedomove.pt";
    private static final String TICKET= "t1";
    private static final StaffMember ANA= new StaffMember("ana-id", "Ana", true, true);
    private static final StaffMember BRUNO= new StaffMember("bruno-id", "Bruno", true, true);

    private TicketRepository tickets;
    private Technicians technicians;
    private Clock clock;
    private TicketAssignmentService service;

    @BeforeEach
    void setUp() {
        tickets= mock(TicketRepository.class);
        technicians= mock(Technicians.class);
        clock= mock(Clock.class);
        given(clock.instant()).willReturn(NOW);
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        service= new TicketAssignmentService(tickets, technicians, clock);
        given(technicians.find(ANA.id())).willReturn(Optional.of(ANA));
        given(technicians.find(BRUNO.id())).willReturn(Optional.of(BRUNO));
    }

    private void current(TicketStatus status, String assigneeId) {
        given(tickets.lock(TICKET)).willReturn(Optional.of(new LockedTicket(TICKET, status, assigneeId)));
    }

    private void assertRefused(String technicianId, HttpStatus status, String message) {
        assertThatThrownBy(() -> service.assign(TICKET, technicianId, RUI))
                .isInstanceOf(TicketException.class)
                .hasMessage(message)
                .extracting(e -> ((TicketException) e).status())
                .isEqualTo(status);
        verify(tickets, never()).assign(any(), any(), any(), any(), any());
    }

    @Test
    void openTicketIsAssignedAndTheChangeIsRecordedByTheAuthorAtTheClockTime() {
        // Testa: AC3, atribuir um ticket OPEN (ainda sem técnico).
        // Como: ticket t1 OPEN sem assignee; o admin Rui atribui-o à Ana; relógio com nanossegundos.
        // Espera: o repositório recebe t1, de null para a Ana, autor Rui, hora do relógio truncada a microssegundos.
        current(TicketStatus.OPEN, null);

        service.assign(TICKET, ANA.id(), RUI);

        verify(tickets).assign(TICKET, null, ANA.id(), RUI, NOW_MICROS);
    }

    @Test
    void assignedTicketIsReassignedFromThePreviousTechnician() {
        // Testa: reatribuir um ticket que já tem técnico.
        // Como: ticket ASSIGNED à Ana; o admin passa-o ao Bruno.
        // Espera: o registo tem from = Ana e to = Bruno.
        current(TicketStatus.ASSIGNED, ANA.id());

        service.assign(TICKET, BRUNO.id(), RUI);

        verify(tickets).assign(TICKET, ANA.id(), BRUNO.id(), RUI, NOW_MICROS);
    }

    @Test
    void theTimeOfTheChangeIsReadAfterTheTicketIsLocked() {
        // Testa: a hora da mudança é lida depois de obter o lock, para duas reatribuições seguidas ficarem por ordem.
        // Como: ticket OPEN; verifica a ordem das chamadas.
        // Espera: lock, depois clock.instant(), depois assign.
        current(TicketStatus.OPEN, null);

        service.assign(TICKET, ANA.id(), RUI);

        var order= inOrder(tickets, clock);
        order.verify(tickets).lock(TICKET);
        order.verify(clock).instant();
        order.verify(tickets).assign(TICKET, null, ANA.id(), RUI, NOW_MICROS);
    }

    @Test
    void unknownTicketIs404() {
        // Testa: atribuir um ticket que não existe.
        // Como: o lock não encontra o ticket.
        // Espera: 404 "Ticket not found" (a mensagem da US10.1) e nada gravado.
        given(tickets.lock(TICKET)).willReturn(Optional.empty());

        assertRefused(ANA.id(), HttpStatus.NOT_FOUND, "Ticket not found");
    }

    @Test
    void closedTicketIs409() {
        // Testa: um ticket fechado não pode ser atribuído.
        // Como: ticket CLOSED, atribuído à Ana.
        // Espera: 409 com mensagem e nada gravado.
        current(TicketStatus.CLOSED, ANA.id());

        assertRefused(BRUNO.id(), HttpStatus.CONFLICT, "A closed ticket cannot be assigned.");
    }

    @Test
    void sameTechnicianIs409() {
        // Testa: atribuir ao técnico que já tem o ticket.
        // Como: ticket ASSIGNED à Ana; pedido para a Ana.
        // Espera: 409 "already assigned to this technician" e nada gravado.
        current(TicketStatus.ASSIGNED, ANA.id());

        assertRefused(ANA.id(), HttpStatus.CONFLICT, "The ticket is already assigned to this technician.");
    }

    @Test
    void unknownTechnicianIs400() {
        // Testa: o técnico tem de existir.
        // Como: ticket OPEN; o id não corresponde a nenhuma conta.
        // Espera: 400 "Technician not found." e nada gravado.
        current(TicketStatus.OPEN, null);
        given(technicians.find("ghost")).willReturn(Optional.empty());

        assertRefused("ghost", HttpStatus.BAD_REQUEST, "Technician not found.");
    }

    @Test
    void accountThatIsNotATechnicianIs400() {
        // Testa: a conta tem de ter role TECHNICIAN.
        // Como: ticket OPEN; a conta é de um admin ativo.
        // Espera: 400 "The account is not a technician." e nada gravado.
        current(TicketStatus.OPEN, null);
        given(technicians.find("admin")).willReturn(Optional.of(new StaffMember("admin", "Rui", false, true)));

        assertRefused("admin", HttpStatus.BAD_REQUEST, "The account is not a technician.");
    }

    @Test
    void inactiveTechnicianIs400() {
        // Testa: o técnico tem de estar ativo (desativado ou ainda sem password).
        // Como: ticket OPEN; técnico inativo.
        // Espera: 400 "The technician is not active." e nada gravado.
        current(TicketStatus.OPEN, null);
        given(technicians.find("off")).willReturn(Optional.of(new StaffMember("off", "Carla", true, false)));

        assertRefused("off", HttpStatus.BAD_REQUEST, "The technician is not active.");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings= {"", "   "})
    void missingTechnicianIs400WithoutLockingTheTicket(String technicianId) {
        // Testa: o técnico é obrigatório no pedido.
        // Como: technicianId nulo, vazio ou só espaços.
        // Espera: 400 "The technician is required." sem tocar no ticket.
        assertRefused(technicianId, HttpStatus.BAD_REQUEST, "The technician is required.");
        verify(tickets, never()).lock(anyString());
    }

    @Test
    void historyOfAnExistingTicketComesFromTheRepository() {
        // Testa: o histórico de atribuições de um ticket.
        // Como: o ticket existe; o repositório tem uma mudança.
        // Espera: a lista do repositório, tal como está.
        var change= new TicketAssignment(null, new AccountRef("ana-id", "Ana"), new AccountRef("rui-id", "Rui"), NOW_MICROS);
        given(tickets.find(TICKET)).willReturn(Optional.of(new MaintenanceTicket(
                TICKET, "EB-1", null, "BRAKE", Severity.MINOR, TicketStatus.ASSIGNED, NOW, NOW)));
        given(tickets.assignments(TICKET)).willReturn(List.of(change));

        assertThat(service.history(TICKET)).containsExactly(change);
    }

    @Test
    void historyOfAnUnknownTicketIs404() {
        // Testa: histórico de um ticket que não existe.
        // Como: o repositório não encontra o ticket.
        // Espera: 404 "Ticket not found".
        given(tickets.find(TICKET)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.history(TICKET)).isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found");
    }

    @Test
    void techniciansAreTheActiveOnes() {
        // Testa: a lista de técnicos para o ecrã de reatribuição.
        // Como: a porta devolve a Ana e o Bruno.
        // Espera: a mesma lista.
        var active= List.of(new AccountRef("ana-id", "Ana"), new AccountRef("bruno-id", "Bruno"));
        given(technicians.active()).willReturn(active);

        assertThat(service.technicians()).isEqualTo(active);
    }
}
