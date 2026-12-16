package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class FleetQueryIT {

    private static final Instant READ_AT= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private VehicleRegistry registry;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String other;
    private String centre;
    private String beach;
    private String bike;
    private String scooter;
    private String otherBike;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Fleet Query Org");
        other= fixtures.client("Other Fleet Query Org");
        centre= fixtures.hub(client, 10);
        beach= fixtures.hub(client, 10);
        bike= fixtures.vehicle(client, centre, "E_BIKE", "AVAILABLE");
        scooter= fixtures.vehicle(client, beach, "E_SCOOTER", "MAINTENANCE");
        otherBike= fixtures.vehicle(other, fixtures.hub(other, 10), "E_BIKE", "UNAVAILABLE");
        fixtures.lastReading(bike, READ_AT);
    }

    private static FleetFilter clients(String... ids) {
        return new FleetFilter(Set.of(), Set.of(), Set.of(ids), Set.of());
    }

    @Test
    void eachRowShowsStateBatteryHubClientAndLastReading() {
        // Testa: que cada linha da consulta traz estado, bateria, hub, cliente e última leitura corretos.
        // Como: base real com um cliente, dois hubs e três veículos, uma leitura na bicicleta e filtro só por esse cliente.
        // Espera: a linha da bicicleta com AVAILABLE, bateria 100, hub centro, nome do cliente e a data READ_AT.
        assertThat(registry.fleet(clients(client))).contains(new FleetRow(
                bike, VehicleType.E_BIKE, null, VehicleState.AVAILABLE, 100, centre, client, "Fleet Query Org", READ_AT,
                null));
    }

    @Test
    void eachRowCarriesTheLastReportedPosition() {
        // Testa: que a consulta da frota traz a última posição de cada veículo, para os mapas da frota.
        // Como: base real; grava uma posição na bicicleta e deixa a trotinete sem nenhuma.
        // Espera: a bicicleta tem essa latitude e longitude; a trotinete tem posição null.
        placeAt(bike, 41.5123, -7.6401);

        var rows= registry.fleet(clients(client));

        assertThat(rows).filteredOn(row -> row.code().equals(bike)).extracting(FleetRow::position)
                .containsExactly(new Location(41.5123, -7.6401));
        assertThat(rows).filteredOn(row -> row.code().equals(scooter)).extracting(FleetRow::position)
                .containsOnlyNulls();
    }

    @Test
    void lastPositionReadsOneVehicle() {
        // Testa: que o registo devolve a última posição de um veículo pelo código.
        // Como: base real; grava uma posição na bicicleta e pergunta pela bicicleta e pela trotinete.
        // Espera: a bicicleta devolve a posição, a trotinete e um código desconhecido devolvem vazio.
        placeAt(bike, 41.5123, -7.6401);

        assertThat(registry.lastPosition(bike)).contains(new Location(41.5123, -7.6401));
        assertThat(registry.lastPosition(scooter)).isEmpty();
        assertThat(registry.lastPosition("NO-SUCH-CODE")).isEmpty();
    }

    private void placeAt(String code, double lat, double lon) {
        jdbc.sql("UPDATE vehicle SET last_position= ST_SetSRID(ST_MakePoint(?, ?), 4326) WHERE code = ?")
                .params(lon, lat, code).update();
    }

    @Test
    void withoutFiltersEveryVehicleIsListedByCode() {
        // Testa: que sem filtros a consulta lista todos os veículos da base, ordenados pelo código.
        // Como: base real com veículos do cliente, de outro cliente e o EB-001 semeado, chamada a fleet sem filtros.
        // Espera: os códigos criados e EB-001 estão presentes e a lista vem ordenada.
        var codes= registry.fleet(FleetFilter.none()).stream().map(FleetRow::code).toList();

        assertThat(codes).contains(bike, scooter, otherBike, "EB-001").isSorted();
    }

    @Test
    void filtersByOneOrMoreClients() {
        // Testa: que o filtro de clientes aceita um ou mais identificadores e isola os veículos de cada um.
        // Como: consulta só com o cliente principal e depois com o principal mais o outro cliente.
        // Espera: o primeiro devolve bicicleta e trotinete do cliente, o segundo acrescenta a bicicleta do outro.
        assertThat(registry.fleet(clients(client))).extracting(FleetRow::code).containsExactlyInAnyOrder(bike, scooter);
        assertThat(registry.fleet(clients(client, other))).extracting(FleetRow::code)
                .containsExactlyInAnyOrder(bike, scooter, otherBike);
    }

    @Test
    void filtersByStateHubAndTypeTogether() {
        // Testa: que os filtros de estado, hub e tipo se aplicam em conjunto, com AND entre filtros.
        // Como: filtro com estados MAINTENANCE ou UNAVAILABLE, hub da praia e tipo E_SCOOTER na base real.
        // Espera: só a trotinete em manutenção na praia é devolvida.
        var maintenanceScootersAtTheBeach= new FleetFilter(
                Set.of(VehicleState.MAINTENANCE, VehicleState.UNAVAILABLE), Set.of(beach), Set.of(), Set.of(VehicleType.E_SCOOTER));

        assertThat(registry.fleet(maintenanceScootersAtTheBeach)).extracting(FleetRow::code).containsExactly(scooter);
    }

    @Test
    void hubCodeFilterIgnoresCase() {
        // Testa: que o filtro de código de hub ignora maiúsculas e minúsculas.
        // Como: filtro com o código do hub centro em minúsculas, sem outros filtros.
        // Espera: só a bicicleta desse hub é devolvida.
        var filter= new FleetFilter(Set.of(), Set.of(centre.toLowerCase()), Set.of(), Set.of());

        assertThat(registry.fleet(filter)).extracting(FleetRow::code).containsExactly(bike);
    }

    @Test
    void malformedClientIdMatchesNothing() {
        // Testa: que um identificador de cliente mal formado não gera erro e não casa com nenhum veículo.
        // Como: filtro de clientes com o texto not-a-uuid na base real.
        // Espera: lista vazia.
        assertThat(registry.fleet(clients("not-a-uuid"))).isEmpty();
    }
}
