package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcRiderTripsIT {

    @Autowired
    private JdbcRiderTrips trips;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String hub;
    private String vehicle;
    private String rider;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Rider trips " + UUID.randomUUID());
        hub= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, hub, "E_BIKE", "IN_USE");
        rider= fixtures.user();
    }

    @Test
    void theTripInProgressOfTheRiderGivesItsVehicle() {
        // Testa: vehicleOfActiveTrip com uma viagem em curso do próprio utilizador.
        // Como: viagem ativa do utilizador no veículo; pergunta com o email dele.
        // Espera: o código do veículo.
        fixtures.startTrip(vehicle, hub, rider);

        assertThat(trips.vehicleOfActiveTrip(Fixtures.emailOf(rider))).contains(vehicle);
    }

    @Test
    void anotherRidersTripIsNotFound() {
        // Testa: ninguém reporta a viagem de outra pessoa.
        // Como: viagem ativa de outro utilizador; pergunta com o email do primeiro.
        // Espera: vazio.
        fixtures.startTrip(vehicle, hub, fixtures.user());

        assertThat(trips.vehicleOfActiveTrip(Fixtures.emailOf(rider))).isEmpty();
    }

    @Test
    void aTripThatAlreadyEndedIsNotFound() {
        // Testa: depois da viagem acabar já não se reporta por aqui.
        // Como: só uma viagem terminada do utilizador.
        // Espera: vazio.
        fixtures.endedTrip(vehicle, hub, rider, Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:20:00Z"));

        assertThat(trips.vehicleOfActiveTrip(Fixtures.emailOf(rider))).isEmpty();
    }

    @Test
    void anEmailIsMatchedIgnoringCase() {
        // Testa: o email da sessão pode vir com outra capitalização.
        // Como: viagem ativa do utilizador; pergunta com o email em maiúsculas.
        // Espera: o código do veículo.
        fixtures.startTrip(vehicle, hub, rider);

        assertThat(trips.vehicleOfActiveTrip(Fixtures.emailOf(rider).toUpperCase())).contains(vehicle);
    }

    @Test
    void aVehicleWithATripInProgressIsInTrip() {
        // Testa: vehicleInTrip com uma viagem em curso, de qualquer utilizador.
        // Como: viagem ativa de outro utilizador no veículo.
        // Espera: true.
        fixtures.startTrip(vehicle, hub, fixtures.user());

        assertThat(trips.vehicleInTrip(vehicle)).isTrue();
    }

    @Test
    void aVehicleWhoseTripsEndedIsNotInTrip() {
        // Testa: vehicleInTrip depois da viagem acabar, e para um veículo sem viagens.
        // Como: só uma viagem terminada no veículo; outro veículo sem viagens.
        // Espera: false nos dois.
        fixtures.endedTrip(vehicle, hub, rider, Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:20:00Z"));

        assertThat(trips.vehicleInTrip(vehicle)).isFalse();
        assertThat(trips.vehicleInTrip("NO-SUCH-VEHICLE")).isFalse();
    }
}
