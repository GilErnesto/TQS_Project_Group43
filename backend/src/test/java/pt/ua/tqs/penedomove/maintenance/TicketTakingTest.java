package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class TicketTakingTest {

    private static final Instant NOW= Instant.parse("2026-12-06T10:00:00.123456789Z");
    private static final Instant NOW_MICROS= Instant.parse("2026-12-06T10:00:00.123456Z");
    private static final String TICKET= "t1";
    private static final String SOFIA_EMAIL= "sofia@penedomove.pt";
    private static final StaffMember SOFIA= new StaffMember("sofia-id", "Sofia", true, true);

    private TicketRepository tickets;
    private Technicians technicians;
    private TicketAssignmentService service;

    @BeforeEach
    void setUp() {
        tickets= mock(TicketRepository.class);
        technicians= mock(Technicians.class);
        var clock= mock(Clock.class);
        given(clock.instant()).willReturn(NOW);
        given(clock.getZone()).willReturn(ZoneOffset.UTC);
        service= new TicketAssignmentService(tickets, technicians, clock);
        given(technicians.findByEmail(SOFIA_EMAIL)).willReturn(Optional.of(SOFIA));
        given(technicians.find(SOFIA.id())).willReturn(Optional.of(SOFIA));
    }

    private void current(TicketStatus status, String assigneeId) {
        given(tickets.lock(TICKET)).willReturn(Optional.of(new LockedTicket(TICKET, status, assigneeId)));
    }

    private void assertRefused(HttpStatus status, String message) {
        assertThatThrownBy(() -> service.take(TICKET, SOFIA_EMAIL))
                .isInstanceOf(TicketException.class)
                .hasMessage(message)
                .extracting(e -> ((TicketException) e).status())
                .isEqualTo(status);
        verify(tickets, never()).assign(any(), any(), any(), any(), any());
    }

    @Test
    void openTicketIsAssignedToTheTechnicianWhoTakesIt() {
        // Testa: AC3, um técnico toma um ticket OPEN.
        // Como: ticket t1 OPEN sem técnico; a Sofia toma-o; relógio com nanossegundos.
        // Espera: o repositório recebe t1, de null para a Sofia, autor o email dela, hora truncada a microssegundos.
        current(TicketStatus.OPEN, null);

        service.take(TICKET, SOFIA_EMAIL);

        verify(tickets).assign(TICKET, null, SOFIA.id(), SOFIA_EMAIL, NOW_MICROS);
    }

    @Test
    void ticketOfAnotherTechnicianIsRefusedWith409() {
        // Testa: só se tomam tickets sem técnico.
        // Como: ticket ASSIGNED ao Bruno; a Sofia tenta tomá-lo.
        // Espera: 409 "The ticket is already assigned." e nada é gravado.
        current(TicketStatus.ASSIGNED, "bruno-id");

        assertRefused(HttpStatus.CONFLICT, "The ticket is already assigned.");
    }

    @Test
    void ticketAlreadyOfTheSameTechnicianIsRefusedWith409() {
        // Testa: tomar um ticket que já é do próprio técnico.
        // Como: ticket ASSIGNED à Sofia; a Sofia toma-o outra vez.
        // Espera: 409 e nenhuma linha nova no histórico.
        current(TicketStatus.ASSIGNED, SOFIA.id());

        assertRefused(HttpStatus.CONFLICT, "The ticket is already assigned.");
    }

    @Test
    void closedTicketIsRefusedWith409() {
        // Testa: um ticket fechado não se toma.
        // Como: ticket CLOSED.
        // Espera: 409 "A closed ticket cannot be taken." e nada é gravado.
        current(TicketStatus.CLOSED, null);

        assertRefused(HttpStatus.CONFLICT, "A closed ticket cannot be taken.");
    }

    @Test
    void unknownTicketIsRefusedWith404() {
        // Testa: um ticket que não existe.
        // Como: o repositório não encontra t1.
        // Espera: 404 "Ticket not found" e nada é gravado.
        given(tickets.lock(TICKET)).willReturn(Optional.empty());

        assertRefused(HttpStatus.NOT_FOUND, "Ticket not found");
    }

    @Test
    void accountThatIsNotFoundByEmailIsRefusedWith400() {
        // Testa: o email da sessão não corresponde a nenhuma conta.
        // Como: ticket OPEN; findByEmail devolve vazio.
        // Espera: 400 "Technician not found." e nada é gravado.
        current(TicketStatus.OPEN, null);
        given(technicians.findByEmail(SOFIA_EMAIL)).willReturn(Optional.empty());

        assertRefused(HttpStatus.BAD_REQUEST, "Technician not found.");
    }

    @Test
    void inactiveTechnicianCannotTakeATicket() {
        // Testa: a regra de técnico ativo vale também ao tomar.
        // Como: ticket OPEN; a conta da Sofia está inativa.
        // Espera: 400 "The technician is not active." e nada é gravado.
        current(TicketStatus.OPEN, null);
        var inactive= new StaffMember(SOFIA.id(), "Sofia", true, false);
        given(technicians.findByEmail(SOFIA_EMAIL)).willReturn(Optional.of(inactive));
        given(technicians.find(SOFIA.id())).willReturn(Optional.of(inactive));

        assertRefused(HttpStatus.BAD_REQUEST, "The technician is not active.");
    }
}
