package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.route.Paths.CRUZAMENTO;
import static pt.ua.tqs.penedomove.route.Paths.HORTA;
import static pt.ua.tqs.penedomove.route.Paths.segment;

import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class RideEstimatorTest {

    /** 12 km/h; e-bike 2 % per km and 5 % per 100 m climbed; e-scooter 3 % and 7 %. */
    private final RideEstimator estimator= new RideEstimator(12, 2, 5, 3, 7);

    private static Path path(double metres, double slopePct) {
        return Path.EMPTY.plus(segment("a", HORTA, CRUZAMENTO, metres, slopePct));
    }

    @Test
    void theTimeIsTheDistanceAtTheScenicSpeedWithStartedMinutesInFull() {
        // Testa: a duração estimada, com cada minuto começado contado por inteiro.
        // Como: 12 km/h em 6000 m e em 6001 m.
        // Espera: 30 e 31 minutos.
        assertThat(estimator.minutes(path(6000, 0))).isEqualTo(30);
        assertThat(estimator.minutes(path(6001, 0))).isEqualTo(31);
    }

    @Test
    void theBatteryDependsOnTheDistanceTheClimbAndTheVehicleType() {
        // Testa: a bateria gasta em 10 km a subir 1 %, ou seja, 100 m de subida.
        // Como: bicicleta 10 x 2 + 5; trotinete 10 x 3 + 7.
        // Espera: 25 % na bicicleta e 37 % na trotinete.
        assertThat(estimator.batteryPercent(path(10_000, 1), VehicleType.E_BIKE)).isEqualTo(25);
        assertThat(estimator.batteryPercent(path(10_000, 1), VehicleType.E_SCOOTER)).isEqualTo(37);
    }

    @Test
    void ridingDownhillDoesNotGiveBatteryBack() {
        // Testa: a descer gasta-se como no plano, sem recuperar bateria.
        // Como: 10 km a descer 5 % numa bicicleta.
        // Espera: os mesmos 20 % do plano.
        assertThat(estimator.batteryPercent(path(10_000, -5), VehicleType.E_BIKE)).isEqualTo(20);
    }

    @Test
    void aFractionOfAPercentIsRoundedUp() {
        // Testa: a estimativa de bateria arredonda para cima, para não prometer de menos.
        // Como: 5100 m planos numa bicicleta, 10,2 %.
        // Espera: 11 %.
        assertThat(estimator.batteryPercent(path(5100, 0), VehicleType.E_BIKE)).isEqualTo(11);
    }
}
