package pt.ua.tqs.penedomove.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.vehicle.VehicleFaulted;

@SpringBootTest
@Transactional
class FaultAlertServiceIT {

    private static final java.util.Set<String> TEST_VEHICLES= java.util.Set.of("EB-001", "EB-002");

    private static final String SOFIA= "sofia@penedomove.pt";

    private static final Instant T1= Instant.parse("2026-11-28T10:00:00Z");
    private static final Instant T2= Instant.parse("2026-11-28T10:05:00Z");

    @Autowired
    private FaultAlertRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private final List<String> openedTickets= new ArrayList<>();
    private List<String> ticketRequests;
    private TicketOpener opener;
    private FaultAlertService service;

    @BeforeEach
    void setUp() {
        ticketRequests= new ArrayList<>();
        opener= (alert, severity, openedBy) -> {
            ticketRequests.add(alert.id() + " " + severity + " " + openedBy);
            var ticket= new Fixtures(jdbc).ticket(alert.vehicleId());
            openedTickets.add(ticket);
            return ticket;
        };
        service= new FaultAlertService(repository, provider(opener));
    }

    @Test
    void faultEventCreatesOpenAlertWithVehicleHubFaultAndReadingTime() {
        // Testa: que o evento VehicleFaulted cria um alerta OPEN com veículo, hub, falha e hora.
        // Como: chama onVehicleFaulted com EB-001, HUB-01, MOTOR e T1 na BD real, em transação revertida.
        // Espera: um alerta com id, os valores do evento, estado OPEN e sem ticketId.
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));

        assertThat(service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).singleElement().satisfies(alert -> {
            assertThat(alert.id()).isNotBlank();
            assertThat(alert.vehicleId()).isEqualTo("EB-001");
            assertThat(alert.hubId()).isEqualTo("HUB-01");
            assertThat(alert.faultCode()).isEqualTo("MOTOR");
            assertThat(alert.readingAt()).isEqualTo(T1);
            assertThat(alert.status()).isEqualTo(AlertStatus.OPEN);
            assertThat(alert.ticketId()).isNull();
        });
    }

    @Test
    void alertWithoutHubIsStillCreated() {
        // Testa: que um evento de falha sem hub cria o alerta com hubId nulo.
        // Como: chama onVehicleFaulted com EB-001, hub null e falha GPS, e filtra os alertas de teste.
        // Espera: um único alerta de EB-001 cujo hubId é nulo.
        service.onVehicleFaulted(new VehicleFaulted("EB-001", null, "GPS", T1));

        assertThat(service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).singleElement().satisfies(alert -> assertThat(alert.hubId()).isNull());
    }

    @Test
    void openAlertsAreListedNewestReadingFirst() {
        // Testa: que openAlerts lista primeiro o alerta com a leitura mais recente.
        // Como: regista falha de EB-001 às 10:00 e de EB-002 às 10:05, e lê a lista filtrada.
        // Espera: a ordem EB-002 e depois EB-001.
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        service.onVehicleFaulted(new VehicleFaulted("EB-002", "HUB-01", "BRAKE", T2));

        assertThat(service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).extracting(FaultAlert::vehicleId).containsExactly("EB-002", "EB-001");
    }

    @Test
    void openingTicketMarksAlertTicketedAndStoresTicketId() {
        // Testa: que abrir ticket marca o alerta como TICKETED e guarda o id do ticket criado.
        // Como: regista falha de EB-001 e abre o ticket com um TicketOpener de teste que grava um ticket na BD.
        // Espera: estado TICKETED, ticketId igual ao criado e o opener chamado uma vez com o id do alerta, a severidade e o técnico.
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();

        var updated= service.openTicket(id, Severity.MINOR, SOFIA);

        assertThat(updated.status()).isEqualTo(AlertStatus.TICKETED);
        assertThat(updated.ticketId()).isEqualTo(openedTickets.get(0));
        assertThat(ticketRequests).containsExactly(id + " MINOR " + SOFIA);
    }

    @Test
    void ticketedAlertLeavesTheOpenList() {
        // Testa: que um alerta com ticket deixa de aparecer na lista de alertas abertos.
        // Como: regista falhas de EB-001 e EB-002, abre o ticket de EB-001 (o mais antigo) e relê a lista.
        // Espera: a lista de abertos contém apenas o alerta de EB-002.
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        service.onVehicleFaulted(new VehicleFaulted("EB-002", "HUB-01", "BRAKE", T2));
        var first= service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(1).id();

        service.openTicket(first, Severity.MINOR, SOFIA);

        assertThat(service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).extracting(FaultAlert::vehicleId).containsExactly("EB-002");
    }

    @Test
    void openingTicketForUnknownAlertFails() {
        // Testa: que abrir ticket para um id desconhecido falha sem chamar o TicketOpener.
        // Como: chama openTicket("nope", Severity.MINOR, SOFIA) sem alertas criados e confere a lista de pedidos do opener.
        // Espera: AlertNotFoundException e nenhum pedido de ticket registado.
        assertThatThrownBy(() -> service.openTicket("nope", Severity.MINOR, SOFIA)).isInstanceOf(AlertNotFoundException.class);
        assertThat(ticketRequests).isEmpty();
    }

    @Test
    void openingTicketTwiceFailsAndOpensOnlyOne() {
        // Testa: que abrir ticket duas vezes para o mesmo alerta falha na segunda e cria um só ticket.
        // Como: regista falha de EB-001, abre o ticket e volta a chamar openTicket com o mesmo id.
        // Espera: AlertAlreadyTicketedException na segunda chamada e o opener chamado uma só vez.
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();
        service.openTicket(id, Severity.MINOR, SOFIA);

        assertThatThrownBy(() -> service.openTicket(id, Severity.MINOR, SOFIA)).isInstanceOf(AlertAlreadyTicketedException.class);
        assertThat(ticketRequests).hasSize(1);
    }

    @Test
    void openingTicketWithoutAnOpenerFailsAndKeepsAlertOpen() {
        // Testa: que sem TicketOpener configurado abrir ticket falha e o alerta fica aberto.
        // Como: cria o serviço com provider sem opener (null), regista falha de EB-001 e tenta abrir ticket.
        // Espera: TicketingUnavailableException e o alerta continua na lista de abertos.
        var withoutOpener= new FaultAlertService(repository, provider(null));
        withoutOpener.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= withoutOpener.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();

        assertThatThrownBy(() -> withoutOpener.openTicket(id, Severity.MINOR, SOFIA)).isInstanceOf(TicketingUnavailableException.class);
        assertThat(withoutOpener.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).hasSize(1);
    }

    @Test
    void failingOpenerLeavesAlertOpen() {
        // Testa: que uma falha do sistema de tickets deixa o alerta aberto e propaga o erro.
        // Como: TicketOpener de teste lança IllegalStateException ao abrir ticket de uma falha de EB-001.
        // Espera: IllegalStateException e o alerta continua na lista de abertos.
        var failing= new FaultAlertService(repository, provider((alert, severity, openedBy) -> {
            throw new IllegalStateException("ticket system down");
        }));
        failing.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= failing.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();

        assertThatThrownBy(() -> failing.openTicket(id, Severity.MINOR, SOFIA)).isInstanceOf(IllegalStateException.class);
        assertThat(failing.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).hasSize(1);
    }

    private static ObjectProvider<TicketOpener> provider(TicketOpener opener) {
        return new ObjectProvider<>() {
            @Override
            public TicketOpener getObject() {
                return getIfAvailable();
            }

            @Override
            public TicketOpener getObject(Object... args) {
                return getIfAvailable();
            }

            @Override
            public TicketOpener getIfAvailable() {
                return opener;
            }

            @Override
            public TicketOpener getIfUnique() {
                return opener;
            }
        };
    }
}
