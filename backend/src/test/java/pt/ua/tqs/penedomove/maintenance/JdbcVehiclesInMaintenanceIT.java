package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@SpringBootTest
@Transactional
class JdbcVehiclesInMaintenanceIT {

    @Autowired
    private JdbcVehiclesInMaintenance vehicles;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String hub;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        hub= fixtures.hub(Fixtures.DEMO_CLIENT, 10, 41.5, -7.6);
    }

    private VehicleInMaintenance listed(String code) {
        var matching= vehicles.all().stream().filter(vehicle -> vehicle.code().equals(code)).toList();
        assertThat(matching).as("%s on the maintenance map", code).hasSize(1);
        return matching.getFirst();
    }

    @Test
    void aVehicleInMaintenanceIsListedAtItsLastReportedPosition() {
        // Testa: all() devolve um veículo em MAINTENANCE com a última posição reportada.
        // Como: e-scooter em manutenção no hub, com posição 41.51, -7.61 e última leitura conhecida.
        // Espera: código, tipo, hub, lat, lon e hora da leitura do veículo.
        var code= fixtures.vehicle(Fixtures.DEMO_CLIENT, hub, "E_SCOOTER", "MAINTENANCE");
        fixtures.position(code, 41.51, -7.61);
        var readAt= Instant.parse("2026-12-08T10:15:00Z");
        fixtures.lastReading(code, readAt);

        var vehicle= listed(code);

        assertThat(vehicle.type()).isEqualTo(VehicleType.E_SCOOTER);
        assertThat(vehicle.hubCode()).isEqualTo(hub);
        assertThat(vehicle.lat()).isCloseTo(41.51, offset(1e-9));
        assertThat(vehicle.lon()).isCloseTo(-7.61, offset(1e-9));
        assertThat(vehicle.lastReadingAt()).isEqualTo(readAt);
    }

    @Test
    void aVehicleThatNeverReportedItsPositionIsShownAtItsHub() {
        // Testa: all() quando o veículo não tem last_position.
        // Como: e-bike em manutenção, sem posição, num hub em 41.5, -7.6.
        // Espera: lat e lon do hub e lastReadingAt nulo.
        var code= fixtures.vehicle(Fixtures.DEMO_CLIENT, hub, "E_BIKE", "MAINTENANCE");

        var vehicle= listed(code);

        assertThat(vehicle.lat()).isEqualTo(41.5);
        assertThat(vehicle.lon()).isEqualTo(-7.6);
        assertThat(vehicle.lastReadingAt()).isNull();
    }

    @Test
    void theFaultIsTheOneOfTheLatestOpenAlert() {
        // Testa: o tipo de avaria vem do alerta OPEN mais recente do veículo.
        // Como: dois alertas OPEN (BRAKE antes, MOTOR depois) e um alerta com ticket (GPS, o mais recente).
        // Espera: alertFaultCode MOTOR.
        var code= fixtures.vehicle(Fixtures.DEMO_CLIENT, hub, "E_BIKE", "MAINTENANCE");
        fixtures.faultAlert(code, "BRAKE", Instant.parse("2026-12-08T09:00:00Z"));
        fixtures.faultAlert(code, "MOTOR", Instant.parse("2026-12-08T10:00:00Z"));
        var ticket= fixtures.ticket(code);
        fixtures.faultAlert(code, "GPS", Instant.parse("2026-12-08T11:00:00Z"));
        jdbc.sql("UPDATE fault_alert SET status = 'TICKETED', ticket_id = CAST(? AS uuid) WHERE fault_code = 'GPS'")
                .params(ticket)
                .update();

        assertThat(listed(code).alertFaultCode()).isEqualTo("MOTOR");
    }

    @Test
    void aVehicleWithoutAlertsHasNoAlertFault() {
        // Testa: veículo posto em manutenção à mão, sem alertas.
        // Como: e-bike em MAINTENANCE sem linhas em fault_alert.
        // Espera: alertFaultCode nulo.
        var code= fixtures.vehicle(Fixtures.DEMO_CLIENT, hub, "E_BIKE", "MAINTENANCE");

        assertThat(listed(code).alertFaultCode()).isNull();
    }

    @Test
    void vehiclesOutsideMaintenanceAreNotListed() {
        // Testa: all() só traz veículos em MAINTENANCE.
        // Como: um veículo em cada um dos outros estados, todos no mesmo hub.
        // Espera: nenhum deles aparece.
        var others= Stream.of("AVAILABLE", "RESERVED", "IN_USE", "UNAVAILABLE", "RETIRED")
                .map(state -> fixtures.vehicle(Fixtures.DEMO_CLIENT, hub, "E_BIKE", state))
                .toList();

        assertThat(vehicles.all()).extracting(VehicleInMaintenance::code).doesNotContainAnyElementsOf(others);
    }
}
