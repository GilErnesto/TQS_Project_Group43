package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.alert.AlertStatus;
import pt.ua.tqs.penedomove.alert.FaultAlert;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleMaintenance;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class MaintenanceTicketServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00.123456789Z");
    private static final Instant NOW_MICROS= Instant.parse("2026-12-01T10:00:00.123456Z");
    private static final String SOFIA= "sofia@penedomove.pt";

    private TicketRepository tickets;
    private VehicleMaintenance vehicles;
    private MaintenanceTicketService service;
    private List<Object> events;

    @BeforeEach
    void setUp() {
        tickets= mock(TicketRepository.class);
        vehicles= mock(VehicleMaintenance.class);
        events= new ArrayList<>();
        service= new MaintenanceTicketService(
                tickets, vehicles, new SlaPolicy(Duration.ofHours(24), Duration.ofHours(72)),
                Clock.fixed(NOW, ZoneOffset.UTC), events::add);
    }

    private static RegisteredVehicle vehicle(String code, VehicleState state) {
        return new RegisteredVehicle(code, VehicleType.E_SCOOTER, "Niu", "c1", "HUB-01", state, 80, NOW);
    }

    private RegisteredVehicle current(String code, VehicleState state) {
        var vehicle= vehicle(code, state);
        given(vehicles.lock(code)).willReturn(Optional.of(vehicle));
        return vehicle;
    }

    private MaintenanceTicket stored() {
        var captor= ArgumentCaptor.forClass(MaintenanceTicket.class);
        verify(tickets).add(captor.capture(), any());
        return captor.getValue();
    }

    private static FaultAlert alert(String vehicleCode, String hubCode) {
        return new FaultAlert("a1", vehicleCode, hubCode, "BRAKE", NOW.minusSeconds(600), AlertStatus.OPEN, null);
    }

    @Test
    void openingATicketAnnouncesItForTheVehicle() {
        // Testa: abrir um ticket anuncia o evento TicketOpened do veículo.
        // Como: abre um ticket BLOCKING para um veículo AVAILABLE com o repositório simulado.
        // Espera: um único evento com o código do veículo e o id do ticket devolvido.
        current("EB-001", VehicleState.AVAILABLE);

        var ticket= service.open(SOFIA, new OpenTicketRequest("EB-001", "BRAKE", Severity.BLOCKING));

        assertThat(events).containsExactly(new TicketOpened("EB-001", ticket.id()));
    }

    @Test
    void manualTicketHasTheVehicleItsHubTheFaultAndA24HourDeadlineWhenBlocking() {
        // Testa: abrir um ticket manualmente com severidade BLOCKING.
        // Como: EB-001 AVAILABLE no HUB-01; o técnico pede um ticket com o código "eb-001" e a falha " BRAKE ".
        // Espera: ticket OPEN com EB-001, HUB-01, BRAKE, aberto agora (em microssegundos) e prazo 24 h depois, guardado com o autor.
        current("EB-001", VehicleState.AVAILABLE);

        var ticket= service.open(SOFIA, new OpenTicketRequest("eb-001", " BRAKE ", Severity.BLOCKING));

        assertThat(ticket.id()).isNotBlank();
        assertThat(ticket.vehicleCode()).isEqualTo("EB-001");
        assertThat(ticket.hubCode()).isEqualTo("HUB-01");
        assertThat(ticket.faultCode()).isEqualTo("BRAKE");
        assertThat(ticket.severity()).isEqualTo(Severity.BLOCKING);
        assertThat(ticket.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(ticket.openedAt()).isEqualTo(NOW_MICROS);
        assertThat(ticket.slaDeadline()).isEqualTo(NOW_MICROS.plus(Duration.ofHours(24)));
        verify(tickets).add(ticket, SOFIA);
    }

    @Test
    void manualMinorTicketIsDue72HoursLater() {
        // Testa: que um ticket MINOR aberto manualmente tem prazo de 72 h.
        // Como: EB-001 AVAILABLE; o técnico pede um ticket MINOR.
        // Espera: prazo igual a openedAt + 72 h.
        current("EB-001", VehicleState.AVAILABLE);

        var ticket= service.open(SOFIA, new OpenTicketRequest("EB-001", "LIGHT", Severity.MINOR));

        assertThat(ticket.slaDeadline()).isEqualTo(ticket.openedAt().plus(Duration.ofHours(72)));
    }

    @Test
    void openingATicketPutsTheVehicleInMaintenanceByTheTechnician() {
        // Testa: AC4, ao abrir o ticket o veículo passa para manutenção, com o técnico como autor.
        // Como: EB-001 AVAILABLE; o técnico abre um ticket manual.
        // Espera: putInMaintenance chamado com o veículo bloqueado, o email do técnico e o instante de abertura.
        var vehicle= current("EB-001", VehicleState.AVAILABLE);

        service.open(SOFIA, new OpenTicketRequest("EB-001", "BRAKE", Severity.BLOCKING));

        verify(vehicles).putInMaintenance(vehicle, SOFIA, NOW_MICROS);
    }

    @Test
    void vehicleWithoutAHubGetsATicketWithoutHub() {
        // Testa: que um veículo sem hub atual pode ter ticket (a coluna hub_id aceita nulo).
        // Como: EB-002 AVAILABLE sem hub; o técnico abre um ticket manual.
        // Espera: o ticket guardado tem hubCode nulo.
        given(vehicles.lock("EB-002")).willReturn(Optional.of(
                new RegisteredVehicle("EB-002", VehicleType.E_BIKE, null, "c1", null, VehicleState.AVAILABLE, 80, NOW)));

        var ticket= service.open(SOFIA, new OpenTicketRequest("EB-002", "BRAKE", Severity.MINOR));

        assertThat(ticket.hubCode()).isNull();
    }

    @Test
    void unknownVehicleIsNotFoundAndNothingIsStored() {
        // Testa: abrir um ticket para um veículo que não existe.
        // Como: lock("XX-404") devolve vazio.
        // Espera: TicketNotFoundException com 404 e nada guardado.
        given(vehicles.lock("XX-404")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest("xx-404", "BRAKE", Severity.MINOR)))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Vehicle not found");
        verify(tickets, never()).add(any(), any());
    }

    @Test
    void secondOpenTicketForTheSameVehicleIsAConflictThatNamesTheOpenTicket() {
        // Testa: um segundo ticket aberto para o mesmo veículo é recusado.
        // Como: EB-001 já em MAINTENANCE com o ticket T-1 aberto.
        // Espera: TicketConflictException com 409 e o id T-1 na mensagem; nada guardado nem mudado no veículo.
        current("EB-001", VehicleState.MAINTENANCE);
        given(tickets.openTicketOf("EB-001")).willReturn(Optional.of("T-1"));

        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest("EB-001", "BRAKE", Severity.MINOR)))
                .isInstanceOf(TicketConflictException.class)
                .hasMessage("The vehicle already has an open ticket: T-1");
        verify(tickets, never()).add(any(), any());
        verify(vehicles, never()).putInMaintenance(any(), any(), any());
    }

    @Test
    void retiredVehicleCannotHaveATicket() {
        // Testa: veículos RETIRED não podem ter ticket.
        // Como: EB-001 RETIRED.
        // Espera: TicketConflictException (409) e nada guardado.
        current("EB-001", VehicleState.RETIRED);

        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest("EB-001", "BRAKE", Severity.MINOR)))
                .isInstanceOf(TicketConflictException.class)
                .hasMessage("A retired vehicle cannot have a maintenance ticket.");
        verify(tickets, never()).add(any(), any());
        verify(vehicles, never()).putInMaintenance(any(), any(), any());
    }

    @Test
    void aRiderReportingDuringTheTripOpensTheTicketAndTheVehicleLeavesService() {
        // Testa: o utilizador reporta a avaria durante a viagem, o ticket abre-se mesmo com o veículo IN_USE.
        // Como: EB-001 IN_USE; a Rita pede um ticket MINOR de MOTOR com openDuringTrip.
        // Espera: ticket OPEN com prazo de 72 h, guardado em nome da Rita, e putInMaintenanceDuringTrip chamado (nunca putInMaintenance).
        var riding= current("EB-001", VehicleState.IN_USE);

        var ticket= service.openDuringTrip("rita@penedomove.pt", new OpenTicketRequest("EB-001", "MOTOR", Severity.MINOR));

        assertThat(ticket.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(ticket.slaDeadline()).isEqualTo(NOW_MICROS.plus(Duration.ofHours(72)));
        verify(vehicles).putInMaintenanceDuringTrip(riding, "rita@penedomove.pt", NOW_MICROS);
        verify(vehicles, never()).putInMaintenance(any(), any(), any());
        verify(tickets).add(ticket, "rita@penedomove.pt");
    }

    @Test
    void aRiderReportingForAVehicleThatAlreadyHasATicketIsRefused() {
        // Testa: um veículo só tem um ticket aberto, também quando o reporte é feito em viagem.
        // Como: EB-001 IN_USE com um ticket aberto.
        // Espera: TicketConflictException e nada gravado.
        current("EB-001", VehicleState.IN_USE);
        given(tickets.openTicketOf("EB-001")).willReturn(Optional.of("t0"));

        assertThatThrownBy(() -> service.openDuringTrip("rita@penedomove.pt", new OpenTicketRequest("EB-001", "MOTOR", Severity.MINOR)))
                .isInstanceOf(TicketConflictException.class);
        verify(tickets, never()).add(any(), any());
    }

    @Test
    void vehicleInUseCannotHaveATicketUntilTheTripEnds() {
        // Testa: decisão do PO, um veículo IN_USE recusa o ticket.
        // Como: EB-001 IN_USE.
        // Espera: TicketConflictException com a mensagem combinada e nada guardado.
        current("EB-001", VehicleState.IN_USE);

        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest("EB-001", "BRAKE", Severity.BLOCKING)))
                .isInstanceOf(TicketConflictException.class)
                .hasMessage("The vehicle is in use; open the ticket after the trip ends.");
        verify(tickets, never()).add(any(), any());
        verify(vehicles, never()).putInMaintenance(any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"AVAILABLE", "RESERVED", "UNAVAILABLE", "MAINTENANCE"})
    void everyOtherStateCanBeTicketed(VehicleState state) {
        // Testa: os estados em que um ticket pode ser aberto (o RESERVED também, por decisão do PO).
        // Como: EB-001 nesse estado e sem ticket aberto.
        // Espera: o ticket é guardado e o veículo passa por putInMaintenance.
        var vehicle= current("EB-001", state);

        service.open(SOFIA, new OpenTicketRequest("EB-001", "BRAKE", Severity.MINOR));

        assertThat(stored().vehicleCode()).isEqualTo("EB-001");
        verify(vehicles).putInMaintenance(vehicle, SOFIA, NOW_MICROS);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings= {"", "   "})
    void faultCodeIsRequired(String faultCode) {
        // Testa: o tipo de falha é obrigatório.
        // Como: pedido com faultCode nulo, vazio ou só com espaços.
        // Espera: InvalidTicketException (400) sem tocar no veículo.
        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest("EB-001", faultCode, Severity.MINOR)))
                .isInstanceOf(InvalidTicketException.class)
                .hasMessage("The type of fault is required.")
                .extracting(e -> ((TicketException) e).status()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(vehicles, never()).lock(any());
    }

    @Test
    void faultCodeOf64CharactersIsAcceptedAnd65IsNot() {
        // Testa: o limite de 64 caracteres do tipo de falha.
        // Como: um pedido com 64 "F" e outro com 65.
        // Espera: o primeiro é guardado; o segundo dá InvalidTicketException.
        current("EB-001", VehicleState.AVAILABLE);

        service.open(SOFIA, new OpenTicketRequest("EB-001", "F".repeat(64), Severity.MINOR));
        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest("EB-001", "F".repeat(65), Severity.MINOR)))
                .isInstanceOf(InvalidTicketException.class)
                .hasMessage("The type of fault has at most 64 characters.");
    }

    @Test
    void severityIsRequired() {
        // Testa: a severidade é obrigatória.
        // Como: pedido sem severidade.
        // Espera: InvalidTicketException com mensagem própria.
        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest("EB-001", "BRAKE", null)))
                .isInstanceOf(InvalidTicketException.class)
                .hasMessage("The severity is required.");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings= {"", "  "})
    void vehicleCodeIsRequired(String code) {
        // Testa: o código do veículo é obrigatório.
        // Como: pedido com vehicleCode nulo, vazio ou só com espaços.
        // Espera: InvalidTicketException.
        assertThatThrownBy(() -> service.open(SOFIA, new OpenTicketRequest(code, "BRAKE", Severity.MINOR)))
                .isInstanceOf(InvalidTicketException.class)
                .hasMessage("The vehicle code is required.");
    }

    @Test
    void ticketFromAnAlertInheritsVehicleHubAndFault() {
        // Testa: abrir um ticket a partir de um alerta de falha.
        // Como: alerta de ES-001 no HUB-02 com falha BRAKE; o veículo está hoje no HUB-01; o técnico escolhe MINOR.
        // Espera: devolve o id do ticket guardado, com ES-001, o hub do alerta (HUB-02), BRAKE, MINOR e prazo de 72 h.
        var vehicle= current("ES-001", VehicleState.MAINTENANCE);

        var id= service.open(alert("ES-001", "HUB-02"), Severity.MINOR, SOFIA);

        var ticket= stored();
        assertThat(ticket.id()).isEqualTo(id);
        assertThat(ticket.vehicleCode()).isEqualTo("ES-001");
        assertThat(ticket.hubCode()).isEqualTo("HUB-02");
        assertThat(ticket.faultCode()).isEqualTo("BRAKE");
        assertThat(ticket.severity()).isEqualTo(Severity.MINOR);
        assertThat(ticket.slaDeadline()).isEqualTo(NOW_MICROS.plus(Duration.ofHours(72)));
        verify(tickets).add(ticket, SOFIA);
        verify(vehicles).putInMaintenance(vehicle, SOFIA, NOW_MICROS);
    }

    @Test
    void alertWithoutHubGivesATicketWithoutHub() {
        // Testa: um alerta sem hub dá um ticket sem hub.
        // Como: alerta de ES-001 com hubId nulo.
        // Espera: ticket guardado com hubCode nulo.
        current("ES-001", VehicleState.MAINTENANCE);

        service.open(alert("ES-001", null), Severity.BLOCKING, SOFIA);

        assertThat(stored().hubCode()).isNull();
    }

    @Test
    void alertForAVehicleThatAlreadyHasAnOpenTicketIsAConflict() {
        // Testa: decisão do PO, um alerta cujo veículo já tem ticket aberto não abre outro.
        // Como: ES-001 com o ticket T-9 aberto (por exemplo, aberto à mão).
        // Espera: TicketConflictException com o id T-9 e nada guardado.
        current("ES-001", VehicleState.MAINTENANCE);
        given(tickets.openTicketOf("ES-001")).willReturn(Optional.of("T-9"));

        assertThatThrownBy(() -> service.open(alert("ES-001", "HUB-01"), Severity.MINOR, SOFIA))
                .isInstanceOf(TicketConflictException.class)
                .hasMessage("The vehicle already has an open ticket: T-9");
        verify(tickets, never()).add(any(), any());
    }

    @Test
    void alertTicketNeedsASeverity() {
        // Testa: a severidade também é obrigatória a partir do alerta.
        // Como: open(alerta, null, técnico).
        // Espera: InvalidTicketException.
        assertThatThrownBy(() -> service.open(alert("ES-001", "HUB-01"), null, SOFIA))
                .isInstanceOf(InvalidTicketException.class)
                .hasMessage("The severity is required.");
    }

    @Test
    void findReturnsTheStoredTicketOrNotFound() {
        // Testa: consultar um ticket pelo id.
        // Como: o repositório conhece T-1 e não conhece T-2.
        // Espera: find("T-1") devolve o ticket; find("T-2") dá TicketNotFoundException.
        var ticket= new MaintenanceTicket("T-1", "EB-001", "HUB-01", "BRAKE", Severity.MINOR, TicketStatus.OPEN, NOW,
                NOW.plus(Duration.ofHours(72)));
        given(tickets.find("T-1")).willReturn(Optional.of(ticket));
        given(tickets.find("T-2")).willReturn(Optional.empty());

        assertThat(service.find("T-1")).isEqualTo(ticket);
        assertThatThrownBy(() -> service.find("T-2"))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found");
    }
}
