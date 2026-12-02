package pt.ua.tqs.penedomove.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ua.tqs.penedomove.testdata.Fixtures.DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JpaClientRepositoryIT {

    @Autowired
    private ClientRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    private static ClientDetails details(String id, String name) {
        return ClientDetails.of(id, new ClientTerms(
                name, ClientType.PARISH_COUNCIL, new BigDecimal("95"), new BigDecimal("90.5"), new BigDecimal("12.25")));
    }

    @Test
    void seededDemoClientsAreAvailable() {
        assertThat(repository.findById(DEMO_CLIENT))
                .contains(new Client(DEMO_CLIENT, "Demo Municipality", ClientType.MUNICIPALITY));
        assertThat(repository.findAll()).extracting(Client::name)
                .contains("Demo Municipality", "Demo Tourism Company");
    }

    @Test
    void addedClientIsFound() {
        var id= uuid();

        repository.add(new Client(id, "New Name", ClientType.PARISH_COUNCIL));

        assertThat(repository.findById(id)).contains(new Client(id, "New Name", ClientType.PARISH_COUNCIL));
    }

    @Test
    void unknownOrMalformedIdIsNotFound() {
        assertThat(repository.findById(uuid())).isEmpty();
        assertThat(repository.findById("not-a-uuid")).isEmpty();
        assertThat(repository.findDetails("not-a-uuid")).isEmpty();
    }

    @Test
    void registeredClientKeepsItsSlaTargetsAndCommission() {
        var client= details(uuid(), "Junta de Cacia");

        repository.register(client);

        assertThat(repository.findDetails(client.id())).contains(client);
        assertThat(repository.findAllDetails()).contains(client);
        assertThat(repository.findById(client.id()))
                .contains(new Client(client.id(), "Junta de Cacia", ClientType.PARISH_COUNCIL));
    }

    @Test
    void replaceStoresTheNewTerms() {
        var id= uuid();
        repository.register(details(id, "Junta de Eixo"));
        var renegotiated= ClientDetails.of(id, new ClientTerms(
                "Junta de Eixo e Eirol", ClientType.MUNICIPALITY, new BigDecimal("97.5"), new BigDecimal("85"),
                new BigDecimal("8")));

        repository.replace(renegotiated);

        assertThat(repository.findDetails(id)).contains(renegotiated);
    }

    @Test
    void removedClientIsHiddenEverywhere() {
        var id= uuid();
        repository.register(details(id, "Junta de Esgueira"));

        repository.markRemoved(id, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(repository.findById(id)).isEmpty();
        assertThat(repository.findDetails(id)).isEmpty();
        assertThat(repository.findAll()).extracting(Client::id).doesNotContain(id);
        assertThat(repository.findAllDetails()).extracting(ClientDetails::id).doesNotContain(id);
    }

    @Test
    void nameIsTakenIgnoringCaseButNotByTheClientItselfOrRemovedClients() {
        var id= uuid();
        repository.register(details(id, "Junta de Aradas"));
        var removed= uuid();
        repository.register(details(removed, "Junta de Oliveirinha"));
        repository.markRemoved(removed, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(repository.nameTaken("junta de ARADAS", null)).isTrue();
        assertThat(repository.nameTaken("Junta de Aradas", id)).isFalse();
        assertThat(repository.nameTaken("Junta de Oliveirinha", null)).isFalse();
        assertThat(repository.nameTaken("Junta Nova", null)).isFalse();
    }

    @Test
    void databaseRefusesTwoActiveClientsWithTheSameName() {
        repository.register(details(uuid(), "Junta de Taboeira"));

        assertThatThrownBy(() -> repository.register(details(uuid(), "JUNTA DE TABOEIRA")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nameOfARemovedClientCanBeUsedAgain() {
        var old= uuid();
        repository.register(details(old, "Junta de Requeixo"));
        repository.markRemoved(old, Instant.parse("2026-12-01T10:00:00Z"));
        var again= details(uuid(), "Junta de Requeixo");

        repository.register(again);

        assertThat(repository.findDetails(again.id())).contains(again);
    }

    @Test
    void clientWithNothingAttachedIsNotInUse() {
        assertThat(repository.inUse(fixtures.client("Empty Org"))).isFalse();
    }

    @Test
    void hubPutsTheClientInUse() {
        var client= fixtures.client("Hub Org");
        fixtures.hub(client, 5);

        assertThat(repository.inUse(client)).isTrue();
    }

    @Test
    void vehiclePutsTheClientInUseUnlessItIsRetired() {
        var client= fixtures.client("Fleet Org");
        var other= fixtures.client("Hub Owner Org");
        var hub= fixtures.hub(other, 5);
        fixtures.vehicle(client, hub, "E_BIKE", "RETIRED");

        assertThat(repository.inUse(client)).isFalse();

        fixtures.vehicle(client, hub, "E_SCOOTER", "MAINTENANCE");

        assertThat(repository.inUse(client)).isTrue();
    }

    @Test
    void activeBookingPutsTheClientInUse() {
        var client= fixtures.client("Booked Org");
        var other= fixtures.client("Other Hub Org");
        var hub= fixtures.hub(other, 5);
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "RETIRED");
        fixtures.booking(bike, hub, "EXPIRED");

        assertThat(repository.inUse(client)).isFalse();

        fixtures.booking(bike, hub, "ACTIVE");

        assertThat(repository.inUse(client)).isTrue();
    }

    @Test
    void removedHubDoesNotKeepTheClientInUse() {
        var client= fixtures.client("Former Hub Org");
        var hub= fixtures.hub(client, 5);
        fixtures.removeHub(hub, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(repository.inUse(client)).isFalse();
    }
}
