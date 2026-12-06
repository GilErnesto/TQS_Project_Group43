package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.Predicate;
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
class VehicleStateIT {

    private static final String PAYLOAD= """
            {"vehicleId":"%s","timestamp":"2026-11-28T10:00:00Z","batteryPercent":%d,\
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
    private VehicleRepository repository;

    @Autowired
    private JdbcClient jdbc;

    @DynamicPropertySource
    static void brokerUrl(DynamicPropertyRegistry registry) {
        registry.add("penedomove.mqtt.broker-url", VehicleStateIT::brokerUrl);
    }

    @BeforeAll
    static void connectPublisher() throws Exception {
        publisher= new MqttClient(brokerUrl(), "it-vehicle-publisher", new MemoryPersistence());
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
    void lowBatteryReadingMakesVehicleUnavailableWithinFiveSeconds() throws Exception {
        // Testa: leitura de bateria baixa publicada por MQTT torna o veículo UNAVAILABLE em menos de 5 segundos.
        // Como: cria um veículo da demo com Fixtures e publica bateria 10, sem falha, no Mosquitto real.
        // Espera: o veículo fica UNAVAILABLE em menos de 5 segundos, medido por awaitVehicle.
        var vehicle= new Fixtures(jdbc).vehicle();
        publish(vehicle, 10, "null");

        assertThat(awaitVehicle(vehicle, v -> v.state() == VehicleState.UNAVAILABLE)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void faultReadingMovesVehicleToMaintenanceWithinFiveSeconds() throws Exception {
        // Testa: leitura com falha MOTOR publicada por MQTT passa o veículo a MAINTENANCE em menos de 5 segundos.
        // Como: cria um veículo com Fixtures e publica no broker real bateria 90 com falha {"code":"MOTOR"}.
        // Espera: o veículo fica MAINTENANCE em menos de 5 segundos, medido por awaitVehicle.
        var vehicle= new Fixtures(jdbc).vehicle();
        publish(vehicle, 90, "{\"code\":\"MOTOR\"}");

        assertThat(awaitVehicle(vehicle, v -> v.state() == VehicleState.MAINTENANCE)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void unknownVehicleIsRejectedAndLaterReadingsStillProcessed() throws Exception {
        // Testa: leitura de veículo desconhecido é ignorada sem travar o processamento das seguintes.
        // Como: publica uma leitura para EB-900 (inexistente) e depois bateria 10 para um veículo da demo.
        // Espera: o veículo da demo fica UNAVAILABLE e EB-900 não existe na base.
        var vehicle= new Fixtures(jdbc).vehicle();
        publish("EB-900", 10, "{\"code\":\"GPS\"}");
        publish(vehicle, 10, "null");

        awaitVehicle(vehicle, v -> v.state() == VehicleState.UNAVAILABLE);
        assertThat(repository.findById("EB-900")).isEmpty();
    }

    private Duration awaitVehicle(String id, Predicate<Vehicle> condition) throws InterruptedException {
        var start= System.nanoTime();
        while (System.nanoTime() - start < Duration.ofSeconds(5).toNanos()) {
            if (repository.findById(id).filter(condition).isPresent()) {
                return Duration.ofNanos(System.nanoTime() - start);
            }
            Thread.sleep(50);
        }
        return Duration.ofSeconds(5);
    }

    private static void publish(String vehicleId, int battery, String fault) throws Exception {
        var payload= PAYLOAD.formatted(vehicleId, battery, fault);
        var message= new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
        message.setQos(1);
        publisher.publish("penedomove/telemetry/" + vehicleId, message);
    }

    private static String brokerUrl() {
        return "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883);
    }
}
