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
        // Testa: que as transições manuais permitidas pela tabela de ciclo de vida são aceites.
        // Como: repete para cada par da lista CsvSource, com bateria 80 e mínimo 20 e chama manualChange.
        // Espera: manualChange devolve o próprio estado de destino pedido.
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
        // Testa: que as transições manuais fora da tabela, incluindo origens RESERVED, IN_USE e RETIRED, são recusadas.
        // Como: repete para cada par da lista CsvSource e chama manualChange com bateria 80 e mínimo 20.
        // Espera: TransitionNotAllowedException com a mensagem "A vehicle cannot go from X to Y by hand".
        assertThatThrownBy(() -> VehicleLifecycle.manualChange(from, to, 80, 20))
                .isInstanceOf(TransitionNotAllowedException.class)
                .hasMessage("A vehicle cannot go from %s to %s by hand".formatted(from, to));
    }

    @Test
    void backToServiceWithLowBatteryWaitsAsUnavailable() {
        // Testa: que um veículo em manutenção só volta a AVAILABLE com bateria igual ou superior ao mínimo.
        // Como: chama manualChange de MAINTENANCE para AVAILABLE com mínimo 20, primeiro com bateria 19 e depois com 20.
        // Espera: bateria 19 devolve UNAVAILABLE e bateria 20 devolve AVAILABLE.
        assertThat(VehicleLifecycle.manualChange(VehicleState.MAINTENANCE, VehicleState.AVAILABLE, 19, 20))
                .isEqualTo(VehicleState.UNAVAILABLE);
        assertThat(VehicleLifecycle.manualChange(VehicleState.MAINTENANCE, VehicleState.AVAILABLE, 20, 20))
                .isEqualTo(VehicleState.AVAILABLE);
    }
}
