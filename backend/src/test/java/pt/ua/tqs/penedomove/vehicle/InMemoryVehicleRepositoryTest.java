package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InMemoryVehicleRepositoryTest {

    @Test
    void seedCountCreatesAvailableVehiclesWithSimulatorIds() {
        var repository= new InMemoryVehicleRepository(3);

        assertThat(repository.findById("EB-001")).hasValueSatisfying(v -> assertThat(v.state()).isEqualTo(VehicleState.AVAILABLE));
        assertThat(repository.findById("EB-003")).isPresent();
        assertThat(repository.findById("EB-004")).isEmpty();
    }

    @Test
    void zeroSeedStartsEmpty() {
        assertThat(new InMemoryVehicleRepository(0).findById("EB-001")).isEmpty();
    }

    @Test
    void saveReplacesTheStoredVehicle() {
        var repository= new InMemoryVehicleRepository(0);

        repository.save(new Vehicle("EB-001", VehicleState.AVAILABLE, 100, null, null, false));
        repository.save(new Vehicle("EB-001", VehicleState.MAINTENANCE, 50, null, null, false));

        assertThat(repository.findById("EB-001").orElseThrow().state()).isEqualTo(VehicleState.MAINTENANCE);
    }

    @Test
    void findByClientIdReturnsOnlyThatOrganisationsVehicles() {
        var repository= new InMemoryVehicleRepository(0);
        var a= new Vehicle("A-1", VehicleState.AVAILABLE, 90, null, "A", false);
        repository.save(a);
        repository.save(new Vehicle("B-1", VehicleState.AVAILABLE, 90, null, "B", false));
        repository.save(new Vehicle("N-1", VehicleState.AVAILABLE, 90, null, null, false));

        assertThat(repository.findByClientId("A")).containsExactly(a);
        assertThat(repository.findByClientId("C")).isEmpty();
    }
}
