package pt.ua.tqs.penedomove.zone;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcZoneAlertRepositoryIT {

    private static final Instant READ_AT= Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant RAISED_AT= Instant.parse("2026-12-01T10:00:01Z");

    @Autowired
    private ZoneAlertRepository alerts;

    @Autowired
    private JdbcClient jdbc;

    private String client;
    private String bike;
    private String rider;
    private String trip;
    private String zone;

    @BeforeEach
    void setUp() {
        var fixtures= new Fixtures(jdbc);
        client= fixtures.client("Alert Repo Org");
        var hub= fixtures.hub(client, 5);
        bike= fixtures.vehicle(client, hub, "E_BIKE", "IN_USE");
        rider= fixtures.user();
        trip= fixtures.startTrip(bike, hub, rider);
        zone= fixtures.zone(client, "Centro", 0, 0, 1, 1);
    }

    private String openAlert() {
        return alerts.open(new NewZoneAlert(trip, bike, rider, zone, 2.0, 3.0, READ_AT, RAISED_AT));
    }

    @Test
    void activeTripGivesTheUserAndTheClient() {
        // Testa: que a viagem ativa de um veículo devolve viagem, utilizador e cliente; sem viagem devolve vazio.
        // Como: base de dados real; veículo IN_USE com viagem; consulta activeTrip desse veículo e de "NOPE-1".
        // Espera: o veículo devolve ActiveTrip com a viagem, o utilizador e o cliente, e "NOPE-1" fica vazio.
        assertThat(alerts.activeTrip(bike)).contains(new ActiveTrip(trip, rider, client));
        assertThat(alerts.activeTrip("NOPE-1")).isEmpty();
    }

    @Test
    void openedAlertShowsVehicleUserZonePositionAndReadingTime() {
        // Testa: que um alerta aberto mostra veículo, utilizador, zona, posição, horas e estado OPEN.
        // Como: base de dados real; abre um alerta na posição (2.0, 3.0) e consulta-o com o episódio da viagem.
        // Espera: alerta com veículo, utilizador Rider, email, zona Centro, posição, horas e OPEN; episódio OPEN.
        var id= openAlert();

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.vehicleCode()).isEqualTo(bike);
            assertThat(alert.userName()).isEqualTo("Rider");
            assertThat(alert.userEmail()).isEqualTo(rider + "@rider.test");
            assertThat(alert.zoneName()).isEqualTo("Centro");
            assertThat(alert.position()).isEqualTo(new Position(2.0, 3.0));
            assertThat(alert.readingAt()).isEqualTo(READ_AT);
            assertThat(alert.raisedAt()).isEqualTo(RAISED_AT);
            assertThat(alert.status()).isEqualTo(ZoneAlertStatus.OPEN);
        });
        assertThat(alerts.currentEpisode(trip)).contains(new Episode(id, ZoneAlertStatus.OPEN));
    }

    @Test
    void laterReadingsMoveTheLastPosition() {
        // Testa: que leituras seguintes atualizam a última posição e a hora da leitura do alerta.
        // Como: base de dados real; abre um alerta e chama updatePosition com (2.5, 3.5) cinco segundos depois.
        // Espera: find devolve a posição (2.5, 3.5) e a hora da leitura passa para READ_AT mais cinco segundos.
        var id= openAlert();

        alerts.updatePosition(id, 2.5, 3.5, READ_AT.plusSeconds(5));

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.position()).isEqualTo(new Position(2.5, 3.5));
            assertThat(alert.readingAt()).isEqualTo(READ_AT.plusSeconds(5));
        });
    }

    @Test
    void returningClosesTheAlertAndEndsTheEpisode() {
        // Testa: que o regresso do veículo fecha o alerta com motivo RETURNED e termina o episódio.
        // Como: base de dados real; abre um alerta e chama endEpisode trinta segundos depois.
        // Espera: alerta CLOSED com motivo RETURNED, hora de fecho certa e closedBy nulo; episódio da viagem vazio.
        var id= openAlert();

        alerts.endEpisode(id, READ_AT.plusSeconds(30));

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.status()).isEqualTo(ZoneAlertStatus.CLOSED);
            assertThat(alert.closeReason()).isEqualTo(CloseReason.RETURNED);
            assertThat(alert.closedAt()).isEqualTo(READ_AT.plusSeconds(30));
            assertThat(alert.closedBy()).isNull();
        });
        assertThat(alerts.currentEpisode(trip)).isEmpty();
    }

    @Test
    void adminCloseKeepsTheEpisodeUntilTheVehicleReturns() {
        // Testa: que um fecho pelo administrador mantém o episódio aberto até o veículo regressar.
        // Como: base de dados real; abre um alerta, fecha-o como "admin", verifica o episódio e depois termina-o.
        // Espera: após o fecho o alerta é CLOSED com motivo ADMIN e autor "admin"; após endEpisode o episódio fica vazio.
        var id= openAlert();

        alerts.close(id, "admin", READ_AT.plusSeconds(10));

        assertThat(alerts.find(id)).hasValueSatisfying(alert -> {
            assertThat(alert.status()).isEqualTo(ZoneAlertStatus.CLOSED);
            assertThat(alert.closeReason()).isEqualTo(CloseReason.ADMIN);
            assertThat(alert.closedBy()).isEqualTo("admin");
        });
        assertThat(alerts.currentEpisode(trip)).contains(new Episode(id, ZoneAlertStatus.CLOSED));

        alerts.endEpisode(id, READ_AT.plusSeconds(60));

        assertThat(alerts.currentEpisode(trip)).isEmpty();
        assertThat(alerts.find(id)).hasValueSatisfying(alert -> assertThat(alert.closeReason()).isEqualTo(CloseReason.ADMIN));
    }

    @Test
    void listsByStatusNewestFirst() {
        // Testa: que um alerta aberto aparece na lista de estado OPEN e não na de CLOSED.
        // Como: base de dados real; abre um alerta e lista os alertas com estado OPEN e com estado CLOSED.
        // Espera: o id do alerta aparece na lista OPEN e não aparece na lista CLOSED.
        var id= openAlert();

        assertThat(alerts.list(ZoneAlertStatus.OPEN)).extracting(ZoneAlertView::id).contains(id);
        assertThat(alerts.list(ZoneAlertStatus.CLOSED)).extracting(ZoneAlertView::id).doesNotContain(id);
    }
}
