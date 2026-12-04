package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class VehicleStateServiceIT {

    private static final Instant NOW= Instant.parse("2026-11-28T10:00:00Z");

    @Autowired
    private VehicleRepository repository;

    @Autowired
    private JdbcClient jdbc;
    private List<Object> events;
    private VehicleStateService service;
    private ListAppender<ILoggingEvent> logs;
    private Logger logger;

    @BeforeEach
    void setUp() {
        events= new ArrayList<>();
        service= new VehicleStateService(repository, events::add, 20);
        logger= (Logger) LoggerFactory.getLogger(VehicleStateService.class);
        logs= new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    @Test
    void batteryAtMinimumKeepsVehicleAvailable() {
        // Testa: bateria no limite mínimo (20%) não tira o veículo do estado AVAILABLE.
        // Como: cria EB-001 AVAILABLE na base real e envia uma leitura com bateria 20 e sem falha.
        // Espera: o estado continua AVAILABLE.
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 20, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.AVAILABLE);
    }

    @Test
    void batteryBelowMinimumMakesAvailableVehicleUnavailable() {
        // Testa: bateria abaixo do mínimo (19%) passa um veículo AVAILABLE a UNAVAILABLE, sem eventos.
        // Como: cria EB-001 AVAILABLE e envia uma leitura com bateria 19 e sem falha.
        // Espera: estado UNAVAILABLE e nenhum evento de estado publicado.
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 19, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void rechargedVehicleBecomesAvailableAgain() {
        // Testa: um veículo UNAVAILABLE volta a AVAILABLE quando a bateria chega aos 20%.
        // Como: cria EB-001 UNAVAILABLE e envia uma leitura com bateria 20 e sem falha.
        // Espera: estado AVAILABLE.
        known("EB-001", VehicleState.UNAVAILABLE);

        service.handle(reading("EB-001", 20, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.AVAILABLE);
    }

    @Test
    void stillLowBatteryKeepsVehicleUnavailableWithoutEvents() {
        // Testa: veículo UNAVAILABLE com bateria ainda baixa (5%) continua UNAVAILABLE sem gerar eventos.
        // Como: cria EB-001 UNAVAILABLE e envia uma leitura com bateria 5 e sem falha.
        // Espera: estado UNAVAILABLE e nenhum evento de estado.
        known("EB-001", VehicleState.UNAVAILABLE);

        service.handle(reading("EB-001", 5, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(stateEvents()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value= VehicleState.class, names= {"AVAILABLE", "UNAVAILABLE"})
    void faultMovesVehicleToMaintenance(VehicleState before) {
        // Testa: uma falha MOTOR move o veículo para MAINTENANCE e publica VehicleFaulted.
        // Como: repete para AVAILABLE e UNAVAILABLE; cria EB-001 nesse estado e envia bateria 80 com falha MOTOR.
        // Espera: estado MAINTENANCE e exatamente um VehicleFaulted (HUB-01, MOTOR, instante NOW).
        known("EB-001", before);

        service.handle(reading("EB-001", 80, "MOTOR"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).containsExactly(new VehicleFaulted("EB-001", "HUB-01", "MOTOR", NOW));
    }

    @Test
    void maintenanceVehicleStaysInMaintenanceWhateverTheBattery() {
        // Testa: veículo em MAINTENANCE fica nesse estado, qualquer que seja a bateria ou a falha.
        // Como: cria EB-001 em MAINTENANCE e envia bateria 100, depois 3, e por fim 50 com falha BRAKE.
        // Espera: estado MAINTENANCE e nenhum evento de estado.
        known("EB-001", VehicleState.MAINTENANCE);

        service.handle(reading("EB-001", 100, null));
        service.handle(reading("EB-001", 3, null));
        service.handle(reading("EB-001", 50, "BRAKE"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void retiredVehicleNeverChangesState() {
        // Testa: veículo RETIRED nunca muda de estado, mesmo com bateria baixa ou falha.
        // Como: cria EB-001 RETIRED e envia uma leitura com bateria 3 e outra com bateria 90 e falha GPS.
        // Espera: estado RETIRED e nenhum evento de estado.
        known("EB-001", VehicleState.RETIRED);

        service.handle(reading("EB-001", 3, null));
        service.handle(reading("EB-001", 90, "GPS"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.RETIRED);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void lowBatteryDuringTripIsIgnored() {
        // Testa: durante uma viagem (IN_USE) a bateria baixa não altera o estado, mas fica guardada.
        // Como: cria EB-001 IN_USE e envia uma leitura com bateria 10 e sem falha.
        // Espera: estado IN_USE, bateria 10 gravada no veículo e nenhum evento de estado.
        known("EB-001", VehicleState.IN_USE);

        service.handle(reading("EB-001", 10, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.IN_USE);
        assertThat(repository.findById("EB-001").orElseThrow().batteryPercent()).isEqualTo(10);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void faultDuringTripMovesToMaintenanceAndRaisesEvent() {
        // Testa: falha durante uma viagem passa o veículo a MAINTENANCE e publica também ActiveTripFaulted.
        // Como: cria EB-001 IN_USE e envia uma leitura com bateria 70 e falha BRAKE.
        // Espera: estado MAINTENANCE e eventos VehicleFaulted (HUB-01, BRAKE) seguido de ActiveTripFaulted.
        known("EB-001", VehicleState.IN_USE);

        service.handle(reading("EB-001", 70, "BRAKE"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).containsExactly(
                new VehicleFaulted("EB-001", "HUB-01", "BRAKE", NOW), new ActiveTripFaulted("EB-001", "BRAKE"));
    }

    @Test
    void faultOnReservedVehicleMovesToMaintenanceAndRaisesEvent() {
        // Testa: falha num veículo RESERVED passa-o a MAINTENANCE e publica ReservationAtRisk.
        // Como: cria EB-001 RESERVED e envia uma leitura com bateria 70 e falha MOTOR.
        // Espera: estado MAINTENANCE e eventos VehicleFaulted (HUB-01, MOTOR) e ReservationAtRisk (EB-001).
        known("EB-001", VehicleState.RESERVED);

        service.handle(reading("EB-001", 70, "MOTOR"));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.MAINTENANCE);
        assertThat(stateEvents()).containsExactly(
                new VehicleFaulted("EB-001", "HUB-01", "MOTOR", NOW), new ReservationAtRisk("EB-001"));
    }

    @Test
    void lowBatteryOnReservedVehicleMakesItUnavailableAndRaisesEvent() {
        // Testa: bateria abaixo do mínimo num veículo RESERVED passa-o a UNAVAILABLE e publica ReservationAtRisk.
        // Como: cria EB-001 RESERVED e envia uma leitura com bateria 19 e sem falha.
        // Espera: estado UNAVAILABLE e apenas um evento ReservationAtRisk (EB-001).
        known("EB-001", VehicleState.RESERVED);

        service.handle(reading("EB-001", 19, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(stateEvents()).containsExactly(new ReservationAtRisk("EB-001"));
    }

    @Test
    void healthyReadingOnReservedVehicleChangesNothing() {
        // Testa: leitura saudável num veículo RESERVED não altera o estado nem gera eventos.
        // Como: cria EB-001 RESERVED e envia uma leitura com bateria 60 e sem falha.
        // Espera: estado RESERVED e nenhum evento de estado.
        known("EB-001", VehicleState.RESERVED);

        service.handle(reading("EB-001", 60, null));

        assertThat(stateOf("EB-001")).isEqualTo(VehicleState.RESERVED);
        assertThat(stateEvents()).isEmpty();
    }

    @Test
    void everyReadingStoresBatteryAndTimestamp() {
        // Testa: cada leitura grava a bateria e o instante da última leitura, mesmo sem mudar o estado.
        // Como: cria EB-001 AVAILABLE, envia uma leitura com bateria 64 no instante NOW e relê o veículo da base.
        // Espera: bateria 64 e lastReadingAt igual a NOW.
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 64, null));

        var vehicle= repository.findById("EB-001").orElseThrow();
        assertThat(vehicle.batteryPercent()).isEqualTo(64);
        assertThat(vehicle.lastReadingAt()).isEqualTo(NOW);
    }

    @Test
    void faultWithoutHubStillRaisesFaultEvent() {
        // Testa: uma falha continua a gerar VehicleFaulted mesmo quando a leitura não traz hub.
        // Como: cria EB-001 AVAILABLE e envia uma leitura com hub null, bateria 80 e falha GPS.
        // Espera: um único VehicleFaulted com hub null, falha GPS e instante NOW.
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(new TelemetryReading("EB-001", NOW, 80, 40.64, -8.65, null, false, "GPS"));

        assertThat(stateEvents()).containsExactly(new VehicleFaulted("EB-001", null, "GPS", NOW));
    }

    @Test
    void repeatedFaultReadingsRaiseOnlyOneFaultEvent() {
        // Testa: leituras repetidas de falha no mesmo episódio geram apenas um evento de estado.
        // Como: cria EB-001 AVAILABLE e envia três leituras com bateria 80 e falhas MOTOR, MOTOR e BRAKE.
        // Espera: exatamente um evento de estado.
        known("EB-001", VehicleState.AVAILABLE);

        service.handle(reading("EB-001", 80, "MOTOR"));
        service.handle(reading("EB-001", 80, "MOTOR"));
        service.handle(reading("EB-001", 80, "BRAKE"));

        assertThat(stateEvents()).hasSize(1);
    }

    @Test
    void stateChangesKeepTheVehiclesOrganisation() {
        // Testa: a mudança de estado não altera a organização (cliente) do veículo.
        // Como: grava EB-001 AVAILABLE do cliente OTHER_DEMO_CLIENT, envia bateria 10 e relê o veículo.
        // Espera: o cliente continua OTHER_DEMO_CLIENT.
        repository.save(new Vehicle("EB-001", VehicleState.AVAILABLE, 100, null, Fixtures.OTHER_DEMO_CLIENT, VehicleType.E_BIKE));

        service.handle(reading("EB-001", 10, null));

        assertThat(repository.findById("EB-001").orElseThrow().clientId()).isEqualTo(Fixtures.OTHER_DEMO_CLIENT);
    }

    @Test
    void stateChangesKeepTheVehicleType() {
        // Testa: a mudança de estado não altera o tipo do veículo.
        // Como: grava EB-001 AVAILABLE do tipo E_SCOOTER, envia uma leitura com bateria 10 e relê o veículo.
        // Espera: o tipo continua E_SCOOTER.
        repository.save(new Vehicle("EB-001", VehicleState.AVAILABLE, 100, null, Fixtures.DEMO_CLIENT, VehicleType.E_SCOOTER));

        service.handle(reading("EB-001", 10, null));

        assertThat(repository.findById("EB-001").orElseThrow().type()).isEqualTo(VehicleType.E_SCOOTER);
    }

    @Test
    void everyStateChangeIsRecordedWithTheHubAndCause() {
        // Testa: cada transição fica registada em vehicle_state_change com o hub e a causa TELEMETRY.
        // Como: cria um veículo com Fixtures em AVAILABLE, envia bateria 10, 5 e 90 e consulta por SQL.
        // Espera: duas linhas, por ordem: AVAILABLE>UNAVAILABLE e UNAVAILABLE>AVAILABLE, em HUB-01/TELEMETRY.
        var code= new Fixtures(jdbc).vehicle();
        known(code, VehicleState.AVAILABLE);

        service.handle(reading(code, 10, null));
        service.handle(reading(code, 5, null));
        service.handle(reading(code, 90, null));

        var changes= jdbc.sql("""
                SELECT c.from_state || '>' || c.to_state || '@' || coalesce(h.code, '-') || '/' || c.cause
                FROM vehicle_state_change c
                JOIN vehicle v ON v.id = c.vehicle_id
                LEFT JOIN hub h ON h.id = c.hub_id
                WHERE v.code = ? ORDER BY c.id""").param(code).query(String.class).list();
        assertThat(changes).containsExactly("AVAILABLE>UNAVAILABLE@HUB-01/TELEMETRY", "UNAVAILABLE>AVAILABLE@HUB-01/TELEMETRY");
    }

    @Test
    void readingStoresTheLastPositionAndTheReportedHub() {
        // Testa: a posição e o hub da última leitura ficam guardados no veículo, e um hub null fica sem hub.
        // Como: cria um veículo com Fixtures; envia leitura sem hub (40.65/-8.66) e depois com HUB-01.
        // Espera: posição "40.65 -8.66 -" e depois "40.64 -8.65 HUB-01", lidas com ST_Y, ST_X e o código do hub.
        var code= new Fixtures(jdbc).vehicle();

        service.handle(new TelemetryReading(code, NOW, 80, 40.65, -8.66, null, false, null));
        assertThat(position(code)).isEqualTo("40.65 -8.66 -");

        service.handle(reading(code, 80, null));
        assertThat(position(code)).isEqualTo("40.64 -8.65 HUB-01");
    }

    private String position(String code) {
        return jdbc.sql("""
                SELECT ST_Y(v.last_position) || ' ' || ST_X(v.last_position) || ' ' || coalesce(h.code, '-')
                FROM vehicle v LEFT JOIN hub h ON h.id = v.hub_id WHERE v.code = ?""")
                .param(code).query(String.class).single();
    }

    @Test
    void unknownVehicleIsRejectedAndLogged() {
        // Testa: leitura de veículo desconhecido é rejeitada sem gravar nada e fica registada em WARN.
        // Como: envia uma leitura para EB-999 com bateria 50 e falha MOTOR e inspeciona os logs capturados.
        // Espera: nenhum EB-999 na base, nenhum evento de estado e um log WARN que menciona EB-999.
        service.handle(reading("EB-999", 50, "MOTOR"));

        assertThat(repository.findById("EB-999")).isEmpty();
        assertThat(stateEvents()).isEmpty();
        assertThat(logs.list)
                .anySatisfy(event -> {
                    assertThat(event.getLevel()).isEqualTo(Level.WARN);
                    assertThat(event.getFormattedMessage()).contains("EB-999");
                });
    }

    private void known(String id, VehicleState state) {
        repository.save(new Vehicle(id, state, 100, null, Fixtures.DEMO_CLIENT, VehicleType.E_BIKE));
    }

    private VehicleState stateOf(String id) {
        return repository.findById(id).orElseThrow().state();
    }

    @Test
    void everyReadingOfAKnownVehicleAnnouncesItsPosition() {
        // Testa: cada leitura de veículo conhecido publica VehiclePositionReported, mas um desconhecido não.
        // Como: envia bateria 80 para EB-001 (existe na demo) e NOPE-1 (não existe) e filtra por tipo.
        // Espera: exatamente um VehiclePositionReported (EB-001, 40.64, -8.65, instante NOW).
        service.handle(reading("EB-001", 80, null));
        service.handle(reading("NOPE-1", 80, null));

        assertThat(events).filteredOn(VehiclePositionReported.class::isInstance)
                .containsExactly(new VehiclePositionReported("EB-001", 40.64, -8.65, NOW));
    }

    private List<Object> stateEvents() {
        return events.stream().filter(event -> !(event instanceof VehiclePositionReported)).toList();
    }

    private static TelemetryReading reading(String id, int battery, String fault) {
        return new TelemetryReading(id, NOW, battery, 40.64, -8.65, "HUB-01", true, fault);
    }
}
