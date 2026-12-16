package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TicketBoardServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-06T10:00:00Z");
    private static final AccountRef ANA= new AccountRef("ana-id", "Ana");

    private static final TicketSummary OVERDUE= summary("late", NOW.minus(Duration.ofMinutes(90)), null);
    private static final TicketSummary DUE_SOON= summary("soon", NOW.plus(Duration.ofHours(3)), ANA);
    private static final TicketSummary ON_TRACK= summary("fine", NOW.plus(Duration.ofHours(10)), null);

    private TicketRepository tickets;
    private TicketBoardService board;

    @BeforeEach
    void setUp() {
        tickets= mock(TicketRepository.class);
        board= new TicketBoardService(tickets, new UrgencyPolicy(Duration.ofHours(4)), Clock.fixed(NOW, ZoneOffset.UTC));
        given(tickets.openTickets()).willReturn(List.of(OVERDUE, DUE_SOON, ON_TRACK));
    }

    private static TicketSummary summary(String id, Instant deadline, AccountRef assignee) {
        return new TicketSummary(id, "EB-" + id, "HUB-01", "Penedo", "BRAKE", Severity.BLOCKING,
                assignee == null ? TicketStatus.OPEN : TicketStatus.ASSIGNED, deadline.minus(Duration.ofHours(24)),
                deadline, assignee);
    }

    @Test
    void everyOpenTicketIsListedInTheRepositoryOrderWithTimeLeftAndUrgency() {
        // Testa: AC1 e AC2, a lista completa sem filtro.
        // Como: o repositório devolve três tickets por prazo (vencido há 90 min, a 3 h, a 10 h); relógio fixo.
        // Espera: os três pela mesma ordem, com timeLeft -90, 180 e 600 minutos e urgência OVERDUE, DUE_SOON, ON_TRACK.
        var listed= board.open(Set.of());

        assertThat(listed).extracting(TicketView::id).containsExactly("late", "soon", "fine");
        assertThat(listed).extracting(TicketView::timeLeft).containsExactly(-90L, 180L, 600L);
        assertThat(listed).extracting(TicketView::urgency)
                .containsExactly(Urgency.OVERDUE, Urgency.DUE_SOON, Urgency.ON_TRACK);
    }

    @Test
    void everyFieldOfTheTicketIsKept() {
        // Testa: o mapeamento de TicketSummary para TicketView.
        // Como: o ticket "soon", atribuído à Ana.
        // Espera: todos os campos iguais, mais o tempo restante e a urgência.
        var soon= board.open(Set.of()).get(1);

        assertThat(soon).isEqualTo(new TicketView("soon", "EB-soon", "HUB-01", "Penedo", "BRAKE", Severity.BLOCKING,
                TicketStatus.ASSIGNED, DUE_SOON.openedAt(), DUE_SOON.slaDeadline(), 180, Urgency.DUE_SOON, ANA));
    }

    @Test
    void filterKeepsOnlyTheGivenUrgenciesInOrder() {
        // Testa: o filtro ?urgency=OVERDUE,DUE_SOON para ver só os críticos.
        // Como: os mesmos três tickets; filtro OVERDUE e DUE_SOON.
        // Espera: só o vencido e o de 3 h, pela ordem do prazo.
        assertThat(board.open(Set.of(Urgency.DUE_SOON, Urgency.OVERDUE)))
                .extracting(TicketView::id).containsExactly("late", "soon");
    }

    @Test
    void filterWithOneUrgency() {
        // Testa: o filtro com um só valor.
        // Como: filtro ON_TRACK.
        // Espera: só o ticket a 10 h.
        assertThat(board.open(Set.of(Urgency.ON_TRACK))).extracting(TicketView::id).containsExactly("fine");
    }

    @Test
    void oneTicketIsShownWithItsUrgency() {
        // Testa: view de um ticket (a resposta da reatribuição).
        // Como: o repositório tem o ticket "late".
        // Espera: a view com OVERDUE e -90 minutos.
        given(tickets.summary("late")).willReturn(Optional.of(OVERDUE));

        assertThat(board.view("late")).extracting(TicketView::urgency, TicketView::timeLeft)
                .containsExactly(Urgency.OVERDUE, -90L);
    }

    @Test
    void unknownTicketIs404() {
        // Testa: view de um ticket que não existe.
        // Como: o repositório não o encontra.
        // Espera: TicketNotFoundException "Ticket not found".
        given(tickets.summary("nope")).willReturn(Optional.empty());

        assertThatThrownBy(() -> board.view("nope")).isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found");
    }
}
