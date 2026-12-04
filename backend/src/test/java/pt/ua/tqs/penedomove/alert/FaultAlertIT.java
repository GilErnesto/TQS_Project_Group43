package pt.ua.tqs.penedomove.alert;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;
import pt.ua.tqs.penedomove.telemetry.MqttTelemetryAdapter;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Testcontainers
class FaultAlertIT {

    private static final String PAYLOAD= """
            {"vehicleId":"%s","timestamp":"2026-11-28T10:00:00Z","batteryPercent":90,\
            "position":{"lat":40.64,"lon":-8.65},"hubId":"HUB-01","locked":true,"fault":%s}""";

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
    private FaultAlertService alerts;

    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void brokerUrl(DynamicPropertyRegistry registry) {
        registry.add("penedomove.mqtt.broker-url", FaultAlertIT::brokerUrl);
    }

    @BeforeAll
    static void connectPublisher() throws Exception {
        publisher= new MqttClient(brokerUrl(), "it-alert-publisher", new MemoryPersistence());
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

    @Test
    void faultReadingRaisesOneAlertWithAllDetailsAndRepeatsAddNone() throws Exception {
        // Testa: que duas leituras iguais com falha via MQTT criam apenas um alerta aberto.
        // Como: publica duas vezes uma leitura com fault BRAKE de um veículo novo no Mosquitto e espera o alerta.
        // Espera: um único alerta desse veículo, em HUB-01, com falha BRAKE e hora 2026-11-28T10:00:00Z.
        var vehicle= new Fixtures(jdbc).vehicle();
        publish(vehicle, "{\"code\":\"BRAKE\"}");
        publish(vehicle, "{\"code\":\"BRAKE\"}");

        var start= System.nanoTime();
        while (alerts.openAlerts().stream().filter(alert -> alert.vehicleId().equals(vehicle)).toList().isEmpty() && System.nanoTime() - start < Duration.ofSeconds(5).toNanos()) {
            Thread.sleep(50);
        }
        Thread.sleep(500);

        assertThat(alerts.openAlerts().stream().filter(alert -> alert.vehicleId().equals(vehicle)).toList()).singleElement().satisfies(alert -> {
            assertThat(alert.vehicleId()).isEqualTo(vehicle);
            assertThat(alert.hubId()).isEqualTo("HUB-01");
            assertThat(alert.faultCode()).isEqualTo("BRAKE");
            assertThat(alert.readingAt()).isEqualTo(Instant.parse("2026-11-28T10:00:00Z"));
        });
    }

    private static void publish(String vehicle, String fault) throws Exception {
        var message= new MqttMessage(PAYLOAD.formatted(vehicle, fault).getBytes(StandardCharsets.UTF_8));
        message.setQos(1);
        publisher.publish("penedomove/telemetry/" + vehicle, message);
    }

    private static String brokerUrl() {
        return "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883);
    }
}
