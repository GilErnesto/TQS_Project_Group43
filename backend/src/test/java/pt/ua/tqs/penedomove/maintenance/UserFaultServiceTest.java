package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserFaultServiceTest {

    private static final String RIDER= "rita@penedomove.pt";
    private static final MaintenanceTicket TICKET= new MaintenanceTicket(
            "t1", "EB-007", null, "MOTOR", Severity.MINOR, TicketStatus.OPEN,
            Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-04T10:00:00Z"));

    private RiderTrips trips;
    private MaintenanceTicketService tickets;
    private UserFaultService service;

    @BeforeEach
    void setUp() {
        trips= mock(RiderTrips.class);
        tickets= mock(MaintenanceTicketService.class);
        service= new UserFaultService(trips, tickets);
    }

    @Test
    void theTicketIsOpenedForTheVehicleOfTheTripInProgressWithTheRidersChoices() {
        // Testa: o utilizador reporta a avaria do veículo da sua viagem em curso.
        // Como: o repositório diz que a Rita vai com o EB-007; o service de tickets devolve t1.
        // Espera: o ticket é aberto em viagem, em nome da Rita, com o EB-007, a avaria e a gravidade escolhidas, e é esse que se devolve.
        given(trips.vehicleOfActiveTrip(RIDER)).willReturn(Optional.of("EB-007"));
        given(tickets.openDuringTrip(RIDER, new OpenTicketRequest("EB-007", "MOTOR", Severity.MINOR))).willReturn(TICKET);

        var ticket= service.report(RIDER, new FaultReportRequest("MOTOR", Severity.MINOR));

        assertThat(ticket).isEqualTo(TICKET);
    }

    @Test
    void withoutATripInProgressTheReportIsNotFoundAndNothingIsOpened() {
        // Testa: só se reporta o veículo de uma viagem em curso.
        // Como: o repositório não conhece nenhuma viagem ativa da Rita.
        // Espera: TicketNotFoundException("You have no trip in progress.") e nenhum ticket é aberto.
        given(trips.vehicleOfActiveTrip(RIDER)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.report(RIDER, new FaultReportRequest("MOTOR", Severity.MINOR)))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("You have no trip in progress.");
        verify(tickets, never()).openDuringTrip(anyString(), any());
    }
}
