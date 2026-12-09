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
            "t1", "EB-007", "HUB-02", "MOTOR", Severity.MINOR, TicketStatus.OPEN,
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
    void theTicketIsOpenedForTheVehicleOfTheEndedTripWithTheRidersChoices() {
        // Testa: o utilizador reporta a avaria do veículo da sua viagem terminada.
        // Como: o repositório diz que a viagem trip-1 da Rita foi com o EB-007; o service de tickets devolve t1.
        // Espera: o ticket é aberto em nome da Rita com o EB-007, a avaria e a gravidade escolhidas, e é esse que se devolve.
        given(trips.vehicleOfEndedTrip(RIDER, "trip-1")).willReturn(Optional.of("EB-007"));
        given(tickets.open(RIDER, new OpenTicketRequest("EB-007", "MOTOR", Severity.MINOR))).willReturn(TICKET);

        var ticket= service.report(RIDER, new FaultReportRequest("trip-1", "MOTOR", Severity.MINOR));

        assertThat(ticket).isEqualTo(TICKET);
    }

    @Test
    void aTripThatIsNotTheRidersOrHasNotEndedIsNotFoundAndNothingIsOpened() {
        // Testa: só se reporta o veículo de uma viagem própria e terminada.
        // Como: o repositório não conhece a viagem para a Rita.
        // Espera: TicketNotFoundException("Trip not found") e nenhum ticket é aberto.
        given(trips.vehicleOfEndedTrip(RIDER, "trip-9")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.report(RIDER, new FaultReportRequest("trip-9", "MOTOR", Severity.MINOR)))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Trip not found");
        verify(tickets, never()).open(anyString(), any());
    }

    @Test
    void aMissingTripIdIsNotFoundToo() {
        // Testa: pedido sem tripId.
        // Como: tripId nulo.
        // Espera: TicketNotFoundException("Trip not found") e nenhum ticket é aberto.
        assertThatThrownBy(() -> service.report(RIDER, new FaultReportRequest(null, "MOTOR", Severity.MINOR)))
                .isInstanceOf(TicketNotFoundException.class);
        verify(tickets, never()).open(anyString(), any());
    }
}
