package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VehicleLifecycleTest {

    @ParameterizedTest(name= "{0} -> {1} is allowed")
    @CsvSource({
        "AVAILABLE, MAINTENANCE",
        "AVAILABLE, RETIRED",
        "UNAVAILABLE, MAINTENANCE",
        "UNAVAILABLE, RETIRED",
        "MAINTENANCE, AVAILABLE",
        "MAINTENANCE, RETIRED"
    })
    void allowedManualChanges(VehicleState from, VehicleState to) {
        assertThat(VehicleLifecycle.manualChange(from, to, 80, 20)).isEqualTo(to);
    }

    @ParameterizedTest(name= "{0} -> {1} is refused")
    @CsvSource({
        "AVAILABLE, AVAILABLE", "AVAILABLE, UNAVAILABLE", "AVAILABLE, RESERVED", "AVAILABLE, IN_USE",
        "UNAVAILABLE, AVAILABLE", "UNAVAILABLE, UNAVAILABLE", "UNAVAILABLE, RESERVED", "UNAVAILABLE, IN_USE",
        "MAINTENANCE, UNAVAILABLE", "MAINTENANCE, MAINTENANCE", "MAINTENANCE, RESERVED", "MAINTENANCE, IN_USE",
        "RESERVED, AVAILABLE", "RESERVED, UNAVAILABLE", "RESERVED, MAINTENANCE", "RESERVED, RETIRED",
        "RESERVED, RESERVED", "RESERVED, IN_USE",
        "IN_USE, AVAILABLE", "IN_USE, UNAVAILABLE", "IN_USE, MAINTENANCE", "IN_USE, RETIRED",
        "IN_USE, RESERVED", "IN_USE, IN_USE",
        "RETIRED, AVAILABLE", "RETIRED, UNAVAILABLE", "RETIRED, MAINTENANCE", "RETIRED, RETIRED",
        "RETIRED, RESERVED", "RETIRED, IN_USE"
    })
    void refusedManualChanges(VehicleState from, VehicleState to) {
        assertThatThrownBy(() -> VehicleLifecycle.manualChange(from, to, 80, 20))
                .isInstanceOf(TransitionNotAllowedException.class)
                .hasMessage("A vehicle cannot go from %s to %s by hand".formatted(from, to));
    }

    @Test
    void backToServiceWithLowBatteryWaitsAsUnavailable() {
        assertThat(VehicleLifecycle.manualChange(VehicleState.MAINTENANCE, VehicleState.AVAILABLE, 19, 20))
                .isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(VehicleLifecycle.manualChange(VehicleState.MAINTENANCE, VehicleState.AVAILABLE, 20, 20))
                .isEqualTo(VehicleState.AVAILABLE);
    }
}
