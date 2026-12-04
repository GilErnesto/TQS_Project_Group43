package pt.ua.tqs.penedomove.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcHubRepositoryIT {

    private static final HubTerms CENTRE= new HubTerms("Centro", new Location(40.6405, -8.6538), 4);
    private static final Instant REMOVED_AT= Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    private HubRepository hubs;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Hub Repo Org");
    }

    @Test
    void addedHubKeepsItsNameLocationCapacityAndClient() {
        // Testa: que um hub inserido guarda nome, localização, capacidade e cliente, com zero veículos.
        // Como: base de dados real; adiciona o hub "HR-001" com CENTRE ao cliente de teste e consulta-o com find.
        // Espera: find devolve um Hub com código HR-001, o cliente, "Centro", 40.6405/-8.6538, capacidade 4 e 0 veículos.
        hubs.add("HR-001", client, CENTRE);

        assertThat(hubs.find("HR-001")).contains(new Hub("HR-001", client, "Centro", new Location(40.6405, -8.6538), 4, 0));
    }

    @Test
    void hubCountsTheVehiclesThatAreNotRetired() {
        // Testa: que o número de veículos de um hub exclui os veículos RETIRED.
        // Como: base de dados real; adiciona o hub "HR-002" e insere veículos AVAILABLE, MAINTENANCE e RETIRED nele.
        // Espera: find e lock devolvem o hub com 2 veículos.
        hubs.add("HR-002", client, CENTRE);
        fixtures.vehicle(client, "HR-002", "E_BIKE", "AVAILABLE");
        fixtures.vehicle(client, "HR-002", "E_BIKE", "MAINTENANCE");
        fixtures.vehicle(client, "HR-002", "E_BIKE", "RETIRED");

        assertThat(hubs.find("HR-002")).hasValueSatisfying(hub -> assertThat(hub.vehicles()).isEqualTo(2));
        assertThat(hubs.lock("HR-002")).hasValueSatisfying(hub -> assertThat(hub.vehicles()).isEqualTo(2));
    }

    @Test
    void listsActiveHubsByCodeOptionallyOfOneClient() {
        // Testa: que a lista de hubs ativos vem ordenada por código, pode filtrar por cliente e ignora os removidos.
        // Como: base de dados real; cria HR-012, HR-011 e HR-014 do cliente, HR-013 de outro cliente, remove HR-014.
        // Espera: por cliente devolve só HR-011 e HR-012; sem filtro contém os hubs ativos e não contém HR-014.
        var other= fixtures.client("Other Hub Repo Org");
        hubs.add("HR-012", client, CENTRE);
        hubs.add("HR-011", client, CENTRE);
        hubs.add("HR-013", other, CENTRE);
        hubs.add("HR-014", client, CENTRE);
        hubs.markRemoved("HR-014", REMOVED_AT);

        assertThat(hubs.findAll(client)).extracting(Hub::code).containsExactly("HR-011", "HR-012");
        assertThat(hubs.findAll(null)).extracting(Hub::code).contains("HR-011", "HR-012", "HR-013", "HUB-01")
                .doesNotContain("HR-014");
    }

    @Test
    void updateChangesNameLocationAndCapacity() {
        // Testa: que update altera nome, localização e capacidade de um hub, mantendo código e cliente.
        // Como: base de dados real; adiciona HR-003 e chama update com "Praia", 40.64/-8.75 e capacidade 9.
        // Espera: find devolve HR-003 com esses novos valores, o mesmo cliente e zero veículos.
        hubs.add("HR-003", client, CENTRE);

        hubs.update("HR-003", new HubTerms("Praia", new Location(40.64, -8.75), 9));

        assertThat(hubs.find("HR-003")).contains(new Hub("HR-003", client, "Praia", new Location(40.64, -8.75), 9, 0));
    }

    @Test
    void removedHubIsHiddenButItsCodeStaysTaken() {
        // Testa: que um hub removido deixa de aparecer, mas o seu código continua ocupado, sem distinguir maiúsculas.
        // Como: base de dados real; adiciona HR-004, marca-o como removido e consulta find, lock e codeTaken.
        // Espera: find e lock ficam vazios, codeTaken é true para HR-004 e hr-004 e false para HR-404.
        hubs.add("HR-004", client, CENTRE);

        hubs.markRemoved("HR-004", REMOVED_AT);

        assertThat(hubs.find("HR-004")).isEmpty();
        assertThat(hubs.lock("HR-004")).isEmpty();
        assertThat(hubs.codeTaken("HR-004")).isTrue();
        assertThat(hubs.codeTaken("hr-004")).isTrue();
        assertThat(hubs.codeTaken("HR-404")).isFalse();
    }

    @Test
    void databaseRefusesADuplicateCode() {
        // Testa: que a base de dados recusa um segundo hub com o mesmo código.
        // Como: base de dados real; adiciona HR-005 duas vezes, com o mesmo cliente e os mesmos termos.
        // Espera: a segunda inserção lança DuplicateKeyException.
        hubs.add("HR-005", client, CENTRE);

        assertThatThrownBy(() -> hubs.add("HR-005", client, CENTRE)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void notRetiredVehiclePutsTheHubInUse() {
        // Testa: que um hub só fica em uso quando tem algum veículo que não está RETIRED.
        // Como: base de dados real; HR-006 com um veículo RETIRED e depois um UNAVAILABLE, consultando inUse.
        // Espera: inUse é false só com o veículo RETIRED e true depois de existir o UNAVAILABLE.
        hubs.add("HR-006", client, CENTRE);
        fixtures.vehicle(client, "HR-006", "E_BIKE", "RETIRED");

        assertThat(hubs.inUse("HR-006")).isFalse();

        fixtures.vehicle(client, "HR-006", "E_SCOOTER", "UNAVAILABLE");

        assertThat(hubs.inUse("HR-006")).isTrue();
    }

    @Test
    void activeBookingPutsTheHubInUse() {
        // Testa: que uma reserva ativa coloca o hub em uso, mesmo quando o veículo associado está RETIRED.
        // Como: base de dados real; adiciona HR-007, insere um veículo RETIRED com reserva CANCELLED e depois uma ACTIVE.
        // Espera: inUse é false com a reserva CANCELLED e true depois de existir a reserva ACTIVE.
        hubs.add("HR-007", client, CENTRE);
        var bike= fixtures.vehicle(client, "HR-007", "E_BIKE", "RETIRED");
        fixtures.booking(bike, "HR-007", "CANCELLED");

        assertThat(hubs.inUse("HR-007")).isFalse();

        fixtures.booking(bike, "HR-007", "ACTIVE");

        assertThat(hubs.inUse("HR-007")).isTrue();
    }
}
