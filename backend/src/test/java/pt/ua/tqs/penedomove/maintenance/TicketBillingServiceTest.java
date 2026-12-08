package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

class TicketBillingServiceTest {

    private static final String TICKET= "t1";
    private static final Instant OPENED= Instant.parse("2026-12-01T10:00:00Z");
    private static final ChargedTrip TRIP= new ChargedTrip("trip-1", new AccountRef("maria-id", "Maria"),
            Instant.parse("2026-11-30T09:00:00Z"), Instant.parse("2026-11-30T10:00:00Z"));

    private TicketRepository tickets;
    private TicketBillingService service;

    @BeforeEach
    void setUp() {
        tickets= mock(TicketRepository.class);
        service= new TicketBillingService(tickets);
        current(TicketStatus.CLOSED);
        given(tickets.lastTripBefore("EB-001", OPENED)).willReturn(Optional.of(TRIP));
    }

    private void current(TicketStatus status) {
        given(tickets.lock(TICKET)).willReturn(Optional.of(new LockedTicket(TICKET, status, "sofia-id")));
        given(tickets.find(TICKET)).willReturn(Optional.of(new MaintenanceTicket(
                TICKET, "EB-001", "HUB-01", "BRAKE", Severity.BLOCKING, status, OPENED, OPENED.plusSeconds(86400))));
    }

    private void assertRefused(Billing billing, HttpStatus status, String message) {
        assertThatThrownBy(() -> service.mark(TICKET, billing))
                .isInstanceOf(TicketException.class)
                .hasMessage(message)
                .extracting(e -> ((TicketException) e).status())
                .isEqualTo(status);
        verify(tickets, never()).markBilling(any(), any(), any());
    }

    @Test
    void chargedRepairIsLinkedToTheLastTripBeforeTheTicketWasOpened() {
        // Testa: US10.5 AC2, um reparo cobrado fica ligado à última viagem do veículo e ao seu utilizador.
        // Como: ticket CLOSED do EB-001, aberto a OPENED; a última viagem antes disso é a da Maria.
        // Espera: o repositório pesquisa a viagem pelo código do veículo e pela hora de abertura, grava CHARGED com essa viagem, e a resposta mostra a viagem e o utilizador.
        var result= service.mark(TICKET, Billing.CHARGED);

        verify(tickets).markBilling(TICKET, Billing.CHARGED, "trip-1");
        assertThat(result).isEqualTo(new TicketBilling(TICKET, "EB-001", Billing.CHARGED, TRIP));
    }

    @Test
    void freeRepairClearsTheTripAndNeverLooksForOne() {
        // Testa: AC1, marcar como grátis tira a ligação à viagem.
        // Como: ticket CLOSED marcado como grátis.
        // Espera: o repositório grava FREE sem viagem, não procura nenhuma viagem, e a resposta não tem viagem.
        var result= service.mark(TICKET, Billing.FREE);

        verify(tickets).markBilling(TICKET, Billing.FREE, null);
        verify(tickets, never()).lastTripBefore(any(), any());
        assertThat(result).isEqualTo(new TicketBilling(TICKET, "EB-001", Billing.FREE, null));
    }

    @Test
    void vehicleWithoutAnEarlierTripCannotBeCharged() {
        // Testa: um reparo cobrado precisa de uma viagem a que se ligar.
        // Como: o repositório não encontra nenhuma viagem antes da abertura do ticket.
        // Espera: 409 com a mensagem fixa e nada é gravado.
        given(tickets.lastTripBefore("EB-001", OPENED)).willReturn(Optional.empty());

        assertRefused(Billing.CHARGED, HttpStatus.CONFLICT,
                "The vehicle has no trip before this ticket, so the repair cannot be charged.");
    }

    @ParameterizedTest
    @EnumSource(value= TicketStatus.class, names= {"OPEN", "ASSIGNED"})
    void ticketThatIsNotClosedCannotBeMarked(TicketStatus status) {
        // Testa: AC1, só um ticket fechado é marcado como grátis ou cobrado.
        // Como: ticket OPEN ou ASSIGNED.
        // Espera: 409 "Only a closed ticket can be marked free or charged." e nada é gravado.
        current(status);

        assertRefused(Billing.CHARGED, HttpStatus.CONFLICT, "Only a closed ticket can be marked free or charged.");
    }

    @Test
    void unknownTicketIsRefusedWith404() {
        // Testa: um ticket que não existe.
        // Como: o repositório não encontra t1.
        // Espera: 404 "Ticket not found" e nada é gravado.
        given(tickets.lock(TICKET)).willReturn(Optional.empty());

        assertRefused(Billing.FREE, HttpStatus.NOT_FOUND, "Ticket not found");
    }

    @Test
    void missingBillingIsRefusedWith400BeforeAnyRead() {
        // Testa: o valor free ou charged é obrigatório.
        // Como: billing nulo.
        // Espera: 400 "The billing is required." e o repositório não é tocado.
        assertThatThrownBy(() -> service.mark(TICKET, null))
                .isInstanceOf(InvalidTicketException.class)
                .hasMessage("The billing is required.");
        verifyNoInteractions(tickets);
    }
}
