package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class VehicleOperationsRepositoryIT {

    private static final Instant AT= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private VehicleRegistry registry;

    @Autowired
    private VehicleRepository vehicles;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String hub;
    private String bike;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Operations Org");
        hub= fixtures.hub(client, 5);
        bike= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
    }

    private long version() {
        return jdbc.sql("SELECT version FROM vehicle WHERE code = ?").param(bike).query(Long.class).single();
    }

    @Test
    void lockReadsTheVehicle() {
        // Testa: que lock devolve o veículo com estado e hub corretos e vazio para um código inexistente.
        // Como: na base de dados real de teste, usa o veículo AVAILABLE criado no setUp e o código NOPE-1.
        // Espera: Optional com estado AVAILABLE e hubCode igual ao hub, e Optional vazio para NOPE-1.
        assertThat(registry.lock(bike)).hasValueSatisfying(vehicle -> {
            assertThat(vehicle.state()).isEqualTo(VehicleState.AVAILABLE);
            assertThat(vehicle.hubCode()).isEqualTo(hub);
        });
        assertThat(registry.lock("NOPE-1")).isEmpty();
    }

    @Test
    void retiringStoresTheStateAndTheTimeAndBumpsTheVersion() {
        // Testa: que changeState grava RETIRED com a hora de reforma e incrementa a versão do veículo.
        // Como: lê a versão, chama changeState para RETIRED com o instante AT e depois lê o veículo e retired_at.
        // Espera: estado RETIRED, retired_at igual a 2026-12-01T10:00:00Z e versão anterior mais 1.
        var before= version();

        registry.changeState(bike, VehicleState.RETIRED, AT);

        assertThat(vehicles.findById(bike)).hasValueSatisfying(v -> assertThat(v.state()).isEqualTo(VehicleState.RETIRED));
        assertThat(jdbc.sql("SELECT retired_at FROM vehicle WHERE code = ?").param(bike).query(OffsetDateTime.class).single().toInstant())
                .isEqualTo(AT);
        assertThat(version()).isEqualTo(before + 1);
    }

    @Test
    void otherStatesLeaveTheRetirementTimeEmpty() {
        // Testa: que mudar para um estado diferente de RETIRED deixa retired_at vazio.
        // Como: chama changeState para MAINTENANCE com o instante AT e consulta o estado e a coluna retired_at.
        // Espera: estado MAINTENANCE e retired_at sem valor.
        registry.changeState(bike, VehicleState.MAINTENANCE, AT);

        assertThat(registry.find(bike)).hasValueSatisfying(v -> assertThat(v.state()).isEqualTo(VehicleState.MAINTENANCE));
        assertThat(jdbc.sql("SELECT retired_at FROM vehicle WHERE code = ?").param(bike).query(OffsetDateTime.class).optional())
                .isEmpty();
    }

    @Test
    void movingChangesTheHubAndTheClientAndBumpsTheVersion() {
        // Testa: que moveTo atualiza o hub e o cliente do veículo e incrementa a versão.
        // Como: cria outro cliente com um hub de capacidade 5, lê a versão e chama moveTo com esse hub e cliente.
        // Espera: find devolve o novo hubCode e clientId e a versão fica anterior mais 1.
        var other= fixtures.client("Other Operations Org");
        var otherHub= fixtures.hub(other, 5);
        var before= version();

        registry.moveTo(bike, otherHub, other);

        assertThat(registry.find(bike)).hasValueSatisfying(v -> {
            assertThat(v.hubCode()).isEqualTo(otherHub);
            assertThat(v.clientId()).isEqualTo(other);
        });
        assertThat(version()).isEqualTo(before + 1);
    }

    @Test
    void historyListsTelemetryAndManualChangesNewestFirst() {
        // Testa: que o histórico junta mudanças por telemetria e manuais, com a mais recente primeiro.
        // Como: grava uma TELEMETRY de AVAILABLE para UNAVAILABLE em AT e uma MANUAL pelo admin 60 segundos depois.
        // Espera: a entrada MANUAL vem primeiro, com autor admin, e a TELEMETRY depois, sem autor e em AT.
        vehicles.recordTelemetryStateChange(bike, VehicleState.AVAILABLE, VehicleState.UNAVAILABLE, hub, AT);
        registry.recordManualChange(bike, VehicleState.UNAVAILABLE, VehicleState.MAINTENANCE, hub, "admin", AT.plusSeconds(60));

        assertThat(registry.history(bike)).containsExactly(
                new VehicleHistoryEntry(VehicleState.UNAVAILABLE, VehicleState.MAINTENANCE, hub, StateChangeCause.MANUAL,
                        "admin", AT.plusSeconds(60)),
                new VehicleHistoryEntry(VehicleState.AVAILABLE, VehicleState.UNAVAILABLE, hub, StateChangeCause.TELEMETRY,
                        null, AT));
    }
}
