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
import pt.ua.tqs.penedomove.vehicle.VehicleFaulted;

@SpringBootTest
@Transactional
class FaultAlertServiceIT {

    private static final java.util.Set<String> TEST_VEHICLES= java.util.Set.of("EB-001", "EB-002");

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
        opener= alert -> {
            ticketRequests.add(alert.id());
            var ticket= new Fixtures(jdbc).ticket(alert.vehicleId());
            openedTickets.add(ticket);
            return ticket;
        };
        service= new FaultAlertService(repository, provider(opener));
    }

    @Test
    void faultEventCreatesOpenAlertWithVehicleHubFaultAndReadingTime() {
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
        service.onVehicleFaulted(new VehicleFaulted("EB-001", null, "GPS", T1));

        assertThat(service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).singleElement().satisfies(alert -> assertThat(alert.hubId()).isNull());
    }

    @Test
    void openAlertsAreListedNewestReadingFirst() {
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        service.onVehicleFaulted(new VehicleFaulted("EB-002", "HUB-01", "BRAKE", T2));

        assertThat(service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).extracting(FaultAlert::vehicleId).containsExactly("EB-002", "EB-001");
    }

    @Test
    void openingTicketMarksAlertTicketedAndStoresTicketId() {
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();

        var updated= service.openTicket(id);

        assertThat(updated.status()).isEqualTo(AlertStatus.TICKETED);
        assertThat(updated.ticketId()).isEqualTo(openedTickets.get(0));
        assertThat(ticketRequests).containsExactly(id);
    }

    @Test
    void ticketedAlertLeavesTheOpenList() {
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        service.onVehicleFaulted(new VehicleFaulted("EB-002", "HUB-01", "BRAKE", T2));
        var first= service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(1).id();

        service.openTicket(first);

        assertThat(service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).extracting(FaultAlert::vehicleId).containsExactly("EB-002");
    }

    @Test
    void openingTicketForUnknownAlertFails() {
        assertThatThrownBy(() -> service.openTicket("nope")).isInstanceOf(AlertNotFoundException.class);
        assertThat(ticketRequests).isEmpty();
    }

    @Test
    void openingTicketTwiceFailsAndOpensOnlyOne() {
        service.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= service.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();
        service.openTicket(id);

        assertThatThrownBy(() -> service.openTicket(id)).isInstanceOf(AlertAlreadyTicketedException.class);
        assertThat(ticketRequests).hasSize(1);
    }

    @Test
    void openingTicketWithoutAnOpenerFailsAndKeepsAlertOpen() {
        var withoutOpener= new FaultAlertService(repository, provider(null));
        withoutOpener.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= withoutOpener.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();

        assertThatThrownBy(() -> withoutOpener.openTicket(id)).isInstanceOf(TicketingUnavailableException.class);
        assertThat(withoutOpener.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList()).hasSize(1);
    }

    @Test
    void failingOpenerLeavesAlertOpen() {
        var failing= new FaultAlertService(repository, provider(alert -> {
            throw new IllegalStateException("ticket system down");
        }));
        failing.onVehicleFaulted(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", T1));
        var id= failing.openAlerts().stream().filter(alert -> TEST_VEHICLES.contains(alert.vehicleId())).toList().get(0).id();

        assertThatThrownBy(() -> failing.openTicket(id)).isInstanceOf(IllegalStateException.class);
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
