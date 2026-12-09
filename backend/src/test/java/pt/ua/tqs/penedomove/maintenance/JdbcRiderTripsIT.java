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
        vehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        rider= fixtures.user();
    }

    @Test
    void anEndedTripOfTheRiderGivesItsVehicle() {
        // Testa: vehicleOfEndedTrip com uma viagem terminada do próprio utilizador.
        // Como: viagem terminada do utilizador no veículo; pergunta com o email dele e o id da viagem.
        // Espera: o código do veículo.
        var trip= fixtures.endedTrip(vehicle, hub, rider, Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:20:00Z"));

        assertThat(trips.vehicleOfEndedTrip(Fixtures.emailOf(rider), trip)).contains(vehicle);
    }

    @Test
    void anotherRidersTripIsNotFound() {
        // Testa: ninguém reporta a viagem de outra pessoa.
        // Como: viagem terminada de outro utilizador; pergunta com o email do primeiro.
        // Espera: vazio.
        var other= fixtures.user();
        var trip= fixtures.endedTrip(vehicle, hub, other, Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:20:00Z"));

        assertThat(trips.vehicleOfEndedTrip(Fixtures.emailOf(rider), trip)).isEmpty();
    }

    @Test
    void aTripStillInProgressIsNotFound() {
        // Testa: só viagens terminadas se reportam.
        // Como: viagem ativa do utilizador.
        // Espera: vazio.
        var trip= fixtures.startTrip(vehicle, hub, rider);

        assertThat(trips.vehicleOfEndedTrip(Fixtures.emailOf(rider), trip)).isEmpty();
    }

    @Test
    void anIdThatIsNotAUuidOrIsUnknownIsNotFound() {
        // Testa: ids inválidos não rebentam.
        // Como: um texto que não é UUID, um UUID desconhecido e um id nulo.
        // Espera: vazio nos três, sem exceção.
        var email= Fixtures.emailOf(rider);

        assertThat(trips.vehicleOfEndedTrip(email, "not-a-uuid")).isEmpty();
        assertThat(trips.vehicleOfEndedTrip(email, UUID.randomUUID().toString())).isEmpty();
        assertThat(trips.vehicleOfEndedTrip(email, null)).isEmpty();
    }
}
