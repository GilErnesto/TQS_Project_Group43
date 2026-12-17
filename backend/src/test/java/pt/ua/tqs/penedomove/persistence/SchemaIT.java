package pt.ua.tqs.penedomove.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ua.tqs.penedomove.testdata.Fixtures.DEMO_CLIENT;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class SchemaIT {

    private static final String HUB_ID= "33333333-3333-3333-3333-333333333301";

    @Autowired
    private JdbcClient jdbc;

    private UUID account(String email) {
        var id= UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, email, password_hash, role, status) VALUES (?, 'X', ?, 'h', 'USER', 'ACTIVE')")
                .params(id, email).update();
        return id;
    }

    private UUID vehicle(String code) {
        var id= UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vehicle (id, code, client_id, type, state, battery_percent)
                VALUES (?, ?, ?, 'E_BIKE', 'AVAILABLE', 90)""")
                .params(id, code, UUID.fromString(DEMO_CLIENT)).update();
        return id;
    }

    private void booking(UUID account, UUID vehicle) {
        jdbc.sql("""
                INSERT INTO booking (id, account_id, vehicle_id, hub_id, rule_set_id, user_profile, status, start_at, hold_until)
                VALUES (?, ?, ?, ?, '44444444-4444-4444-4444-444444444401', 'TOURIST', 'ACTIVE',
                        now(), now() + interval '20 minutes')""")
                .params(UUID.randomUUID(), account, vehicle, UUID.fromString(HUB_ID)).update();
    }

    @Test
    void demoDataHasFiftyVehiclesAtTheSimulatorHubs() {
        // Testa: que os dados de demo deixam pelo menos 50 veículos nos cinco hubs do simulador.
        // Como: conta os veículos com o hub_id de HUB-01 a HUB-05 e lê a capacidade do HUB-01 com JdbcClient.
        // Espera: a contagem é maior ou igual a 50 e a capacidade do HUB-01 continua exatamente 60.
        assertThat(jdbc.sql("""
                SELECT count(*) FROM vehicle v JOIN hub h ON h.id = v.hub_id
                WHERE h.code IN ('HUB-01', 'HUB-02', 'HUB-03', 'HUB-04', 'HUB-05')""")
                .query(Long.class).single()).isGreaterThanOrEqualTo(50L);
        assertThat(jdbc.sql("SELECT capacity FROM hub WHERE code = 'HUB-01'").query(Integer.class).single()).isEqualTo(60);
    }

    @Test
    void postgisAnswersDistanceQueriesOnHubs() {
        // Testa: que o PostGIS calcula em metros a distância entre a localização do HUB-01 e um ponto próximo.
        // Como: executa ST_Distance em geografia entre a localização do HUB-01 e o ponto -7.6447, 41.5106.
        // Espera: a distância está entre 1000 e 1200 metros.
        var metres= jdbc.sql("""
                SELECT ST_Distance(location::geography, ST_SetSRID(ST_MakePoint(-7.6447, 41.5106), 4326)::geography)
                FROM hub WHERE code = 'HUB-01'""").query(Double.class).single();

        assertThat(metres).isBetween(1000.0, 1200.0);
    }

    @Test
    void aVehicleCannotHaveTwoActiveBookings() {
        // Testa: que a base de dados recusa duas reservas ativas para o mesmo veículo.
        // Como: cria o veículo SCHEMA-1 e uma reserva ativa de uma conta; tenta outra reserva ativa para o mesmo veículo.
        // Espera: a segunda inserção lança DataIntegrityViolationException.
        var vehicle= vehicle("SCHEMA-1");
        booking(account("schema-a@example.com"), vehicle);

        assertThatThrownBy(() -> booking(account("schema-b@example.com"), vehicle))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aUserCannotHaveTwoActiveBookings() {
        // Testa: que a base de dados recusa duas reservas ativas do mesmo utilizador, em veículos diferentes.
        // Como: cria uma conta com uma reserva ativa do SCHEMA-2; tenta outra reserva da mesma conta no SCHEMA-3.
        // Espera: a segunda inserção lança DataIntegrityViolationException.
        var user= account("schema-c@example.com");
        booking(user, vehicle("SCHEMA-2"));

        assertThatThrownBy(() -> booking(user, vehicle("SCHEMA-3")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void clientManagerWithoutClientIsRefused() {
        // Testa: que a base de dados recusa um gestor de cliente sem cliente associado.
        // Como: insere com JdbcClient uma conta com papel CLIENT_MANAGER e sem client_id.
        // Espera: a inserção lança DataIntegrityViolationException.
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO account (id, name, email, password_hash, role, status)
                VALUES (?, 'X', 'schema-cm@example.com', 'h', 'CLIENT_MANAGER', 'ACTIVE')""")
                .param(UUID.randomUUID()).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateVehicleCodeIsRefused() {
        // Testa: que a base de dados recusa um código de veículo já existente.
        // Como: tenta criar um veículo com o código EB-001, que já existe nos dados de demo.
        // Espera: a inserção lança DataIntegrityViolationException.
        assertThatThrownBy(() -> vehicle("EB-001")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void readingsOfATripAreFoundThroughAPartialIndex() {
        // Testa: que desligar as leituras de uma viagem, no fim dela, não precisa de ler a tabela toda.
        // Como: lê no catálogo do PostgreSQL a coluna e a condição do índice telemetry_reading_trip_idx.
        // Espera: o índice existe sobre trip_id e é parcial, só com as leituras que têm viagem.
        var index= jdbc.sql("""
                SELECT pg_get_indexdef(i.indexrelid, 1, true) AS indexed, i.indnatts AS columns,
                       pg_get_expr(i.indpred, i.indrelid) AS predicate
                FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
                WHERE c.relname = 'telemetry_reading_trip_idx' AND i.indrelid = 'telemetry_reading'::regclass""")
                .query().listOfRows();

        assertThat(index).singleElement().satisfies(row -> {
            assertThat(row.get("indexed")).isEqualTo("trip_id");
            assertThat(((Number) row.get("columns")).intValue()).isEqualTo(1);
            assertThat(row.get("predicate")).isEqualTo("(trip_id IS NOT NULL)");
        });
    }

    @Test
    void noShowChargeNeedsTheBookingItComesFrom() {
        // Testa: que uma cobrança de no-show não pode ser criada sem referência à reserva de origem.
        // Como: cria uma conta e tenta inserir com JdbcClient uma cobrança NO_SHOW de 4,00 euros, pendente.
        // Espera: a inserção lança DataIntegrityViolationException.
        var user= account("schema-d@example.com");

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO charge (id, account_id, kind, amount, status, due_at)
                VALUES (?, ?, 'NO_SHOW', 4.00, 'PENDING', now())""")
                .params(UUID.randomUUID(), user).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
