package pt.ua.tqs.penedomove.zone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.telemetry.MqttTelemetryAdapter;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ZoneExitIT {

    private static final String PAYLOAD= """
            {"vehicleId":"%s","timestamp":"2026-12-01T10:00:00Z","batteryPercent":90,\
            "position":{"lat":%s,"lon":-8.65},"hubId":null,"locked":false,"fault":null}""";

    @Container
    static final GenericContainer<?> MOSQUITTO= new GenericContainer<>("eclipse-mosquitto:2")
            .withExposedPorts(1883)
            .withCopyFileToContainer(
                    MountableFile.forHostPath(Path.of("..", "infra", "mosquitto", "mosquitto.conf")),
                    "/mosquitto/config/mosquitto.conf")
            .waitingFor(Wait.forLogMessage(".*running.*\\n", 1));

    private static MqttClient publisher;

    @Autowired
    private MqttTelemetryAdapter adapter;

    @Autowired
    private ZoneAlertRepository alerts;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void brokerUrl(DynamicPropertyRegistry registry) {
        registry.add("penedomove.mqtt.broker-url", ZoneExitIT::brokerUrl);
    }

    private static String brokerUrl() {
        return "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883);
    }

    @BeforeAll
    static void connectPublisher() throws Exception {
        publisher= new MqttClient(brokerUrl(), "it-zone-publisher", new MemoryPersistence());
        publisher.connect();
    }

    @AfterAll
    static void disconnectPublisher() throws Exception {
        publisher.disconnect();
        publisher.close();
    }

    @BeforeEach
    void awaitSubscription() throws Exception {
        for (int attempt= 0; attempt < 100 && !adapter.isSubscribed(); attempt++) {
            Thread.sleep(100);
        }
        assertThat(adapter.isSubscribed()).as("adapter subscribed to the telemetry topic").isTrue();
    }

    private static void publish(String vehicle, double lat) throws Exception {
        var message= new MqttMessage(PAYLOAD.formatted(vehicle, lat).getBytes(StandardCharsets.UTF_8));
        message.setQos(1);
        publisher.publish("penedomove/telemetry/" + vehicle, message);
    }

    private static <T> Optional<T> waitFor(Supplier<Optional<T>> probe, Duration limit) throws InterruptedException {
        var deadline= System.nanoTime() + limit.toNanos();
        while (System.nanoTime() < deadline) {
            var value= probe.get();
            if (value.isPresent()) {
                return value;
            }
            Thread.sleep(20);
        }
        return Optional.empty();
    }

    private MockHttpSession login(String email, String password) throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void leavingTheZoneRaisesAnAlertWithinTenSecondsAndReturningClosesIt() throws Exception {
        // Testa: que sair da zona gera alerta em menos de dez segundos, notifica o utilizador e fecha ao regressar.
        // Como: MQTT real com Mosquitto; cria cliente, veículo IN_USE, utilizador, viagem e zona; publica 40.80 e 40.65.
        // Espera: alerta em menos de 10 s com email, posição 40.8 e zona Centro; notificação ZONE_EXIT; fecha como RETURNED.
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Zone Exit Org " + UUID.randomUUID());
        var hub= fixtures.hub(client, 5);
        var bike= fixtures.vehicle(client, hub, "E_BIKE", "IN_USE");
        var email= "rider-" + UUID.randomUUID() + "@example.test";
        var rider= UUID.randomUUID().toString();
        accounts.add(new Account(rider, "Emma", email, encoder.encode("correct-horse"), Role.USER, null, AccountStatus.ACTIVE));
        var trip= fixtures.startTrip(bike, hub, rider);
        fixtures.zone(client, "Centro", -8.70, 40.60, -8.60, 40.70);

        var published= System.nanoTime();
        publish(bike, 40.80);
        var episode= waitFor(() -> alerts.currentEpisode(trip), Duration.ofSeconds(10));
        var elapsed= Duration.ofNanos(System.nanoTime() - published);

        assertThat(episode).as("alert raised").isPresent();
        assertThat(elapsed).isLessThan(Duration.ofSeconds(10));
        mvc.perform(get("/api/admin/zone-alerts").session(login("admin", "admin")))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].userEmail".formatted(bike), contains(email)))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].position.lat".formatted(bike), contains(40.8)))
                .andExpect(jsonPath("$[?(@.vehicleCode == '%s')].zoneName".formatted(bike), contains("Centro")));
        mvc.perform(get("/api/user/notifications").session(login(email, "correct-horse")))
                .andExpect(jsonPath("$[*].type", hasItem("ZONE_EXIT")));

        publish(bike, 40.65);
        var closed= waitFor(() -> alerts.find(episode.get().alertId())
                .filter(alert -> alert.status() == ZoneAlertStatus.CLOSED), Duration.ofSeconds(10));

        assertThat(closed).hasValueSatisfying(alert -> assertThat(alert.closeReason()).isEqualTo(CloseReason.RETURNED));
    }
}
