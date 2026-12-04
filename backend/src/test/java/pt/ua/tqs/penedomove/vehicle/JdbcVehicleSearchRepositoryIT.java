package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcVehicleSearchRepositoryIT {

    private static final int MINIMUM_BATTERY= 20;
    private static final double LAT= 41.2;
    private static final double LON= -7.9;

    @Autowired
    private VehicleSearchRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;
    private String near;
    private String far;
    private String bikeNear;
    private String scooterNear;
    private String bikeFar;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Search Org");
        near= fixtures.hub(client, 10, LAT, LON);
        far= fixtures.hub(client, 10, LAT + 0.1, LON);
        bikeNear= fixtures.vehicle(client, near, "E_BIKE", "AVAILABLE");
        scooterNear= fixtures.vehicle(client, near, "E_SCOOTER", "AVAILABLE");
        bikeFar= fixtures.vehicle(client, far, "E_BIKE", "AVAILABLE");
        fixtures.battery(scooterNear, 60);
    }

    private static VehicleSearch at(String hubCode) {
        return VehicleSearch.of(hubCode, null, null, null);
    }

    @Test
    void onlyAvailableVehiclesWithEnoughBatteryAreReturned() {
        // Testa: que só voltam veículos AVAILABLE com bateria igual ou acima do mínimo de 20%.
        // Como: base de dados real; cria RESERVED, MAINTENANCE, AVAILABLE com bateria 19 e 20 no hub perto.
        // Espera: os dois do setUp e o de bateria 20; sem os RESERVED, os de manutenção nem o de bateria 19.
        var reserved= fixtures.vehicle(client, near, "E_BIKE", "RESERVED");
        var inMaintenance= fixtures.vehicle(client, near, "E_BIKE", "MAINTENANCE");
        var lowBattery= fixtures.vehicle(client, near, "E_BIKE", "AVAILABLE");
        var atTheMinimum= fixtures.vehicle(client, near, "E_BIKE", "AVAILABLE");
        fixtures.battery(lowBattery, MINIMUM_BATTERY - 1);
        fixtures.battery(atTheMinimum, MINIMUM_BATTERY);

        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactlyInAnyOrder(bikeNear, scooterNear, atTheMinimum)
                .doesNotContain(reserved, inMaintenance, lowBattery);
    }

    @Test
    void eachRowShowsTheHubTheTypeAndTheBattery() {
        // Testa: que cada linha traz o hub, o nome, o tipo, a bateria e o cliente do veículo.
        // Como: base de dados real; pesquisa no hub perto e compara com a linha da scooter de bateria 60.
        // Espera: a lista contém a linha com o hub, nome "Hub " seguido do código, distância null e bateria 60.
        assertThat(repository.available(at(near), MINIMUM_BATTERY)).contains(
                new AvailableVehicleRow(near, "Hub " + near, null, scooterNear, VehicleType.E_SCOOTER, 60, client));
    }

    @Test
    void eachRowCarriesTheClientThatOwnsTheVehicle() {
        // Testa: que cada linha indica o cliente dono do veículo, mesmo quando dois clientes partilham o hub.
        // Como: base de dados real; cria um segundo cliente com uma bicicleta disponível no mesmo hub perto.
        // Espera: os pares código e cliente esperados: os dois do cliente de teste e o do outro cliente.
        var otherClient= fixtures.client("Other Search Org");
        var otherBike= fixtures.vehicle(otherClient, near, "E_BIKE", "AVAILABLE");

        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode, AvailableVehicleRow::clientId)
                .containsExactlyInAnyOrder(
                        tuple(bikeNear, client), tuple(scooterNear, client), tuple(otherBike, otherClient));
    }

    @Test
    void filtersByHubIgnoringCase() {
        // Testa: que o filtro por hub ignora maiúsculas e minúsculas no código.
        // Como: base de dados real; pesquisa pelo código do hub distante escrito em minúsculas.
        // Espera: só a bicicleta bikeFar, do hub distante.
        assertThat(repository.available(at(far.toLowerCase()), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactly(bikeFar);
    }

    @Test
    void filtersByType() {
        // Testa: que o filtro por tipo devolve só os veículos desse tipo dentro do hub.
        // Como: base de dados real; pesquisa no hub perto com o tipo E_SCOOTER.
        // Espera: só o código scooterNear.
        var scooters= VehicleSearch.of(near, VehicleType.E_SCOOTER, null, null);

        assertThat(repository.available(scooters, MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactly(scooterNear);
    }

    @Test
    void withALocationHubsComeNearestFirstWithTheirDistance() {
        // Testa: que com localização os hubs vêm do mais próximo para o mais distante, com a distância.
        // Como: base de dados real; pesquisa com E_BIKE em LAT, LON; o hub distante fica 0.1 grau a norte.
        // Espera: hubs perto e depois longe, distância 0 e entre 11000 e 11300 metros, ordenados por distância.
        var rows= repository.available(VehicleSearch.of(null, VehicleType.E_BIKE, LAT, LON), MINIMUM_BATTERY);

        assertThat(rows).extracting(AvailableVehicleRow::hubCode).startsWith(near, far);
        assertThat(rows.getFirst().distanceMetres()).isZero();
        assertThat(rows.get(1).distanceMetres()).isBetween(11_000L, 11_300L);
        assertThat(rows).extracting(AvailableVehicleRow::distanceMetres).isSorted();
    }

    @Test
    void withoutALocationThereIsNoDistance() {
        // Testa: que sem localização a distância fica vazia em todas as linhas.
        // Como: base de dados real; pesquisa no hub perto sem coordenadas.
        // Espera: todas as distâncias são null.
        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::distanceMetres)
                .containsOnlyNulls();
    }

    @Test
    void insideAHubTheFullestBatteriesComeFirst() {
        // Testa: que dentro de um hub os veículos com mais bateria vêm primeiro.
        // Como: base de dados real; pesquisa no hub perto com a bicicleta de bateria 100 e a scooter de 60.
        // Espera: os códigos bikeNear e depois scooterNear, por esta ordem.
        assertThat(repository.available(at(near), MINIMUM_BATTERY))
                .extracting(AvailableVehicleRow::vehicleCode)
                .containsExactly(bikeNear, scooterNear);
    }

    @Test
    void vehiclesAtARemovedHubAreNotOffered() {
        // Testa: que os veículos de um hub removido deixam de ser oferecidos na pesquisa.
        // Como: base de dados real; remove o hub distante a 1 de dezembro de 2026 e pesquisa nele.
        // Espera: lista vazia.
        fixtures.removeHub(far, Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(repository.available(at(far), MINIMUM_BATTERY)).isEmpty();
    }
}
