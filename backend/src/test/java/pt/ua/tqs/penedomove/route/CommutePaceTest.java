package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.route.Paths.CRUZAMENTO;
import static pt.ua.tqs.penedomove.route.Paths.HORTA;
import static pt.ua.tqs.penedomove.route.Paths.segment;

import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class CommutePaceTest {

    /** 20 km/h on the flat; each 100 m climbed adds 3 minutes to an e-bike and 4 to an e-scooter. */
    private final CommutePace pace= new CommutePace(20, 3, 4);

    private static Path path(double metres, double slopePct) {
        return Path.EMPTY.plus(segment("a", HORTA, CRUZAMENTO, metres, slopePct));
    }

    @Test
    void onTheFlatTheTimeIsTheDistanceAtTheCommutingSpeed() {
        // Testa: o tempo no plano depende só da distância.
        // Como: 5 km planos a 20 km/h.
        // Espera: 15 minutos, na bicicleta e na trotinete.
        assertThat(pace.minutes(path(5000, 0), VehicleType.E_BIKE)).isEqualTo(15.0);
        assertThat(pace.minutes(path(5000, 0), VehicleType.E_SCOOTER)).isEqualTo(15.0);
    }

    @Test
    void climbingTakesLongerAndLongerStillOnAScooter() {
        // Testa: US5.2, o declive conta para o tempo.
        // Como: 5 km a subir 4 %, ou seja, 200 m de subida.
        // Espera: mais 6 minutos na bicicleta (21) e mais 8 na trotinete (23).
        assertThat(pace.minutes(path(5000, 4), VehicleType.E_BIKE)).isEqualTo(21.0);
        assertThat(pace.minutes(path(5000, 4), VehicleType.E_SCOOTER)).isEqualTo(23.0);
    }

    @Test
    void goingDownIsNotFasterThanTheFlat() {
        // Testa: a descer não se promete mais velocidade, por segurança.
        // Como: 5 km a descer 4 %.
        // Espera: os mesmos 15 minutos do plano.
        assertThat(pace.minutes(path(5000, -4), VehicleType.E_BIKE)).isEqualTo(15.0);
    }
}
