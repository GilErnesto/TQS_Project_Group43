package pt.ua.tqs.penedomove.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.testdata.Fixtures.DEMO_CLIENT;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaClientRepositoryIT {

    @Autowired
    private ClientRepository repository;

    @Test
    void seededDemoClientsAreAvailable() {
        assertThat(repository.findById(DEMO_CLIENT))
                .contains(new Client(DEMO_CLIENT, "Demo Municipality", ClientType.MUNICIPALITY));
        assertThat(repository.findAll()).extracting(Client::name)
                .contains("Demo Municipality", "Demo Tourism Company");
    }

    @Test
    void savedClientIsFoundAndSaveReplacesIt() {
        var id= uuid();

        repository.save(new Client(id, "Old Name", ClientType.PARISH_COUNCIL));
        repository.save(new Client(id, "New Name", ClientType.PARISH_COUNCIL));

        assertThat(repository.findById(id)).contains(new Client(id, "New Name", ClientType.PARISH_COUNCIL));
    }

    @Test
    void unknownOrMalformedIdIsNotFound() {
        assertThat(repository.findById(uuid())).isEmpty();
        assertThat(repository.findById("not-a-uuid")).isEmpty();
    }
}
