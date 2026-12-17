package pt.ua.tqs.penedomove.telemetry;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class TelemetryStoreIT {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private TelemetryStore store;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void savingStoresEveryFieldOfTheReading() {
        // Testa: uma leitura guardada fica na tabela telemetry_reading com todos os campos.
        // Como: guarda uma leitura com falha BRAKE, bateria 73 e posição conhecida para um veículo novo.
        // Espera: uma linha com bateria 73, falha BRAKE, trancado, hora da leitura e coordenadas iguais às da leitura.
        var vehicle= new Fixtures(jdbc).vehicle();

        store.save(new TelemetryReading(vehicle, NOW, 73, 41.5, -7.6, "HUB-01", true, "BRAKE"));

        var row= jdbc.sql("""
                SELECT r.battery_percent, r.fault_code, r.locked, r.read_at, ST_Y(r.position) AS lat, ST_X(r.position) AS lon
                FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id WHERE v.code = ?""")
                .params(vehicle).query().singleRow();
        assertThat(row.get("battery_percent")).isEqualTo(73);
        assertThat(row.get("fault_code")).isEqualTo("BRAKE");
        assertThat(row.get("locked")).isEqualTo(true);
        assertThat(((java.sql.Timestamp) row.get("read_at")).toInstant()).isEqualTo(NOW);
        assertThat((double) row.get("lat")).isEqualTo(41.5);
        assertThat((double) row.get("lon")).isEqualTo(-7.6);
    }

    @Test
    void readingWithoutFaultStoresNullFaultCode() {
        // Testa: sem falha, fault_code fica nulo.
        // Como: guarda uma leitura sem falha.
        // Espera: a linha tem fault_code nulo.
        var vehicle= new Fixtures(jdbc).vehicle();

        store.save(new TelemetryReading(vehicle, NOW, 90, 41.5, -7.6, null, false, null));

        var fault= jdbc.sql("""
                SELECT r.fault_code FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id WHERE v.code = ?""")
                .params(vehicle).query(String.class).optional();
        assertThat(fault).isEmpty();
        assertThat(count(vehicle)).isEqualTo(1);
    }

    @Test
    void readingOfAnUnknownVehicleStoresNothing() {
        // Testa: uma leitura de um código que não existe não cria linhas.
        // Como: guarda uma leitura de um veículo inexistente.
        // Espera: a tabela não ganha nenhuma linha dessa leitura.
        var before= jdbc.sql("SELECT count(*) FROM telemetry_reading").query(Long.class).single();

        store.save(new TelemetryReading("NOPE-0000", NOW, 90, 41.5, -7.6, null, true, null));

        assertThat(jdbc.sql("SELECT count(*) FROM telemetry_reading").query(Long.class).single()).isEqualTo(before);
    }

    @Test
    void deletingOlderThanTheCutoffKeepsTheNewerReadings() {
        // Testa: a purga apaga só as leituras anteriores ao limite.
        // Como: guarda leituras com 40, 31 e 1 dias e apaga as anteriores a 30 dias.
        // Espera: apaga 2 linhas e fica 1, a mais recente.
        var vehicle= new Fixtures(jdbc).vehicle();
        for (var days : new int[] {40, 31, 1}) {
            store.save(new TelemetryReading(vehicle, NOW.minusSeconds(days * 86400L), 80, 41.5, -7.6, null, true, null));
        }

        var removed= store.deleteOlderThan(NOW.minusSeconds(30 * 86400L));

        assertThat(removed).isEqualTo(2);
        assertThat(count(vehicle)).isEqualTo(1);
    }

    @Test
    void unlinkTripClearsOnlyThatTripsReadings() {
        // Testa: desligar uma viagem tira o trip_id só às leituras dessa viagem e mantém as linhas.
        // Como: inicia duas viagens ativas em veículos diferentes, guarda uma leitura de cada veículo e desliga a primeira viagem.
        // Espera: a leitura do primeiro veículo fica sem trip_id, a do segundo mantém a sua viagem e as duas linhas continuam na tabela.
        var fixtures= new Fixtures(jdbc);
        var firstVehicle= fixtures.vehicle();
        var secondVehicle= fixtures.vehicle();
        var firstTrip= fixtures.startTrip(firstVehicle, "HUB-01", fixtures.user());
        var secondTrip= fixtures.startTrip(secondVehicle, "HUB-01", fixtures.user());
        store.save(new TelemetryReading(firstVehicle, NOW, 73, 41.5, -7.6, "HUB-01", true, null));
        store.save(new TelemetryReading(secondVehicle, NOW, 73, 41.5, -7.6, "HUB-01", true, null));

        store.unlinkTrip(firstTrip);

        assertThat(tripOf(firstVehicle)).isNull();
        assertThat(tripOf(secondVehicle)).isEqualTo(secondTrip);
        assertThat(count(firstVehicle)).isEqualTo(1);
        assertThat(count(secondVehicle)).isEqualTo(1);
    }

    @Test
    void unlinkTripWithAnInvalidIdChangesNothing() {
        // Testa: um identificador de viagem que não é UUID não lança erro nem altera as leituras.
        // Como: guarda uma leitura de um veículo com viagem ativa e desliga o texto "nao-e-uuid".
        // Espera: nenhuma exceção e a leitura continua ligada à viagem.
        var fixtures= new Fixtures(jdbc);
        var vehicle= fixtures.vehicle();
        var trip= fixtures.startTrip(vehicle, "HUB-01", fixtures.user());
        store.save(new TelemetryReading(vehicle, NOW, 73, 41.5, -7.6, "HUB-01", true, null));

        store.unlinkTrip("nao-e-uuid");

        assertThat(tripOf(vehicle)).isEqualTo(trip);
    }

    private String tripOf(String vehicle) {
        return jdbc.sql("""
                SELECT r.trip_id FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id WHERE v.code = ?""")
                .params(vehicle).query(String.class).list().getFirst();
    }

    private long count(String vehicle) {
        return jdbc.sql("SELECT count(*) FROM telemetry_reading r JOIN vehicle v ON v.id = r.vehicle_id WHERE v.code = ?")
                .params(vehicle).query(Long.class).single();
    }
}
