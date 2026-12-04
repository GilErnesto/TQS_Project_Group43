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
        // Testa: que os clientes de demonstração criados pelas migrações estão disponíveis.
        // Como: procura o cliente DEMO_CLIENT por id e lista os nomes de todos os clientes.
        // Espera: Demo Municipality com tipo MUNICIPALITY, e a lista contém os dois clientes de demonstração.
        assertThat(repository.findById(DEMO_CLIENT))
                .contains(new Client(DEMO_CLIENT, "Demo Municipality", ClientType.MUNICIPALITY));
        assertThat(repository.findAll()).extracting(Client::name)
                .contains("Demo Municipality", "Demo Tourism Company");
    }

    @Test
    void addedClientIsFound() {
        // Testa: que um cliente guardado com add fica encontrado por id.
        // Como: add de cliente com UUID novo, nome "New Name" e tipo PARISH_COUNCIL; depois findById.
        // Espera: findById devolve o mesmo cliente.
        var id= uuid();

        repository.add(new Client(id, "New Name", ClientType.PARISH_COUNCIL));

        assertThat(repository.findById(id)).contains(new Client(id, "New Name", ClientType.PARISH_COUNCIL));
    }

    @Test
    void unknownOrMalformedIdIsNotFound() {
        // Testa: que ids desconhecidos ou mal formados não encontram cliente.
        // Como: procura um UUID aleatório e o texto "not-a-uuid" em findById e findDetails.
        // Espera: Optional vazio em todas as consultas.
        assertThat(repository.findById(uuid())).isEmpty();
        assertThat(repository.findById("not-a-uuid")).isEmpty();
        assertThat(repository.findDetails("not-a-uuid")).isEmpty();
    }

    @Test
    void registeredClientKeepsItsSlaTargetsAndCommission() {
        // Testa: que um cliente registado mantém metas SLA e comissão nas leituras de detalhe.
        // Como: regista Junta de Cacia com metas 95 e 90.5 e comissão 12.25; lê por id e na lista.
        // Espera: findDetails, findAllDetails e findById devolvem os mesmos valores.
        var client= details(uuid(), "Junta de Cacia");

        repository.register(client);

        assertThat(repository.findDetails(client.id())).contains(client);
        assertThat(repository.findAllDetails()).contains(client);
        assertThat(repository.findById(client.id()))
                .contains(new Client(client.id(), "Junta de Cacia", ClientType.PARISH_COUNCIL));
    }

    @Test
    void replaceStoresTheNewTerms() {
        // Testa: que replace substitui nome, tipo, metas e comissão de um cliente.
        // Como: regista Junta de Eixo e depois substitui por Junta de Eixo e Eirol, MUNICIPALITY, comissão 8.
        // Espera: findDetails devolve os novos termos.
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
        // Testa: que um cliente removido (soft delete) desaparece de todas as consultas.
        // Como: regista Junta de Esgueira e marca-o como removido em 2026-12-01 10:00 UTC.
        // Espera: vazio em findById e findDetails, e ausente das duas listas.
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
        // Testa: que nameTaken ignora maiúsculas e não conta o próprio cliente nem os removidos.
        // Como: regista Junta de Aradas e Junta de Oliveirinha (depois removida) e consulta vários nomes.
        // Espera: true só para "junta de ARADAS" sem excluir o id; false para o próprio, removidos e nomes novos.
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
        // Testa: que a BD recusa dois clientes ativos com o mesmo nome, sem distinguir maiúsculas.
        // Como: regista Junta de Taboeira e tenta registar "JUNTA DE TABOEIRA" com outro id.
        // Espera: DataIntegrityViolationException pelo índice único.
        repository.register(details(uuid(), "Junta de Taboeira"));

        assertThatThrownBy(() -> repository.register(details(uuid(), "JUNTA DE TABOEIRA")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nameOfARemovedClientCanBeUsedAgain() {
        // Testa: que o nome de um cliente removido pode ser reutilizado.
        // Como: regista Junta de Requeixo, marca-o como removido e regista outro cliente com o mesmo nome.
        // Espera: o novo cliente fica encontrado pelo id, sem erro.
        var old= uuid();
        repository.register(details(old, "Junta de Requeixo"));
        repository.markRemoved(old, Instant.parse("2026-12-01T10:00:00Z"));
        var again= details(uuid(), "Junta de Requeixo");

        repository.register(again);

        assertThat(repository.findDetails(again.id())).contains(again);
    }

    @Test
    void clientWithNothingAttachedIsNotInUse() {
        // Testa: que um cliente sem hubs, veículos nem reservas não está em uso.
        // Como: cria o cliente "Empty Org" com Fixtures e consulta inUse.
        // Espera: false.
        assertThat(repository.inUse(fixtures.client("Empty Org"))).isFalse();
    }

    @Test
    void hubPutsTheClientInUse() {
        // Testa: que ter um hub ativo põe o cliente em uso.
        // Como: cria o cliente "Hub Org" e um hub de capacidade 5 com Fixtures; consulta inUse.
        // Espera: true.
        var client= fixtures.client("Hub Org");
        fixtures.hub(client, 5);

        assertThat(repository.inUse(client)).isTrue();
    }

    @Test
    void vehiclePutsTheClientInUseUnlessItIsRetired() {
        // Testa: que um veículo não retirado põe o cliente em uso, mas um veículo RETIRED não.
        // Como: veículo RETIRED do cliente num hub de outro cliente; depois um veículo MAINTENANCE do mesmo cliente.
        // Espera: inUse falso com o RETIRED e verdadeiro depois do MAINTENANCE.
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
        // Testa: que uma reserva ativa põe o cliente em uso, mas uma reserva expirada não.
        // Como: veículo RETIRED com reserva EXPIRED; depois uma reserva ACTIVE do mesmo veículo.
        // Espera: inUse falso com a reserva expirada e verdadeiro com a ativa.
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
        // Testa: que um hub removido já não põe o cliente em uso.
        // Como: cria cliente com hub de capacidade 5, marca o hub como removido em 2026-12-01 10:00 UTC.
        // Espera: inUse devolve false.
        var client= fixtures.client("Former Hub Org");
        var hub= fixtures.hub(client, 5);
        fixtures.removeHub(hub, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(repository.inUse(client)).isFalse();
    }
}
