package pt.ua.tqs.penedomove.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class InMemoryClientRepositoryTest {

    @Test
    void seedEntriesBecomeClientsWithIdAndName() {
        var repository= new InMemoryClientRepository(List.of("penedo:Penedo Municipality", "tur:Tourism Co"));

        assertThat(repository.findAll()).containsExactlyInAnyOrder(
                new Client("penedo", "Penedo Municipality"), new Client("tur", "Tourism Co"));
        assertThat(repository.findById("penedo")).contains(new Client("penedo", "Penedo Municipality"));
    }

    @Test
    void nameMayContainColons() {
        var repository= new InMemoryClientRepository(List.of("a:Name: with colon"));

        assertThat(repository.findById("a")).contains(new Client("a", "Name: with colon"));
    }

    @Test
    void emptySeedStartsEmpty() {
        var repository= new InMemoryClientRepository(List.of());

        assertThat(repository.findAll()).isEmpty();
        assertThat(repository.findById("x")).isEmpty();
    }

    @Test
    void malformedSeedEntryFailsLoudly() {
        assertThatThrownBy(() -> new InMemoryClientRepository(List.of("no-colon-here")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no-colon-here");
    }

    @Test
    void saveAddsOrReplacesAClient() {
        var repository= new InMemoryClientRepository(List.of());

        repository.save(new Client("a", "Old"));
        repository.save(new Client("a", "New"));

        assertThat(repository.findAll()).containsExactly(new Client("a", "New"));
    }
}
