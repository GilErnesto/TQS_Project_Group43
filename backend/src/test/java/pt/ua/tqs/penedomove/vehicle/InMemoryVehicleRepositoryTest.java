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

        repository.save(new Vehicle("EB-001", VehicleState.AVAILABLE, 100, null));
        repository.save(new Vehicle("EB-001", VehicleState.MAINTENANCE, 50, null));

        assertThat(repository.findById("EB-001").orElseThrow().state()).isEqualTo(VehicleState.MAINTENANCE);
    }
}
