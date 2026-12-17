package pt.ua.tqs.penedomove.telemetry;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

@SpringBootTest
@Testcontainers
class MqttTelemetryAdapterIT {

    private static final BlockingQueue<TelemetryReading> RECEIVED= new LinkedBlockingQueue<>();
    private static final AtomicBoolean FAIL_NEXT= new AtomicBoolean(false);
    private static final AtomicInteger LOCK_FAILURES= new AtomicInteger(0);
    private static final AtomicInteger CALLS= new AtomicInteger(0);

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

    @DynamicPropertySource
    static void brokerUrl(DynamicPropertyRegistry registry) {
        registry.add("penedomove.mqtt.broker-url", MqttTelemetryAdapterIT::brokerUrl);
    }

    @BeforeAll
    static void connectPublisher() throws Exception {
        publisher= new MqttClient(brokerUrl(), "it-publisher", new MemoryPersistence());
        publisher.connect();
    }

    @AfterAll
    static void disconnectPublisher() throws Exception {
        publisher.disconnect();
        publisher.close();
    }

    @BeforeEach
    void awaitSubscriptionAndClear() throws Exception {
        for (int attempt= 0; attempt < 100 && !adapter.isSubscribed(); attempt++) {
            Thread.sleep(100);
        }
        assertThat(adapter.isSubscribed()).as("adapter subscribed to the telemetry topic").isTrue();
        RECEIVED.clear();
        FAIL_NEXT.set(false);
        LOCK_FAILURES.set(0);
        CALLS.set(0);
    }

    @Test
    void validReadingReachesTheHandlerWithinFiveSeconds() throws Exception {
        // Testa: que uma leitura válida publicada no broker chega ao handler em menos de cinco segundos.
        // Como: publica TelemetrySamples.VALID para EB-001 no Mosquitto de teste e espera até 5 s pela leitura.
        // Espera: a leitura recebida tem EB-001, bateria 87 e chegou em menos de 5 s.
        var sentAt= System.nanoTime();

        publish("EB-001", TelemetrySamples.VALID);

        var reading= RECEIVED.poll(5, TimeUnit.SECONDS);
        assertThat(reading).isNotNull();
        assertThat(reading.vehicleId()).isEqualTo("EB-001");
        assertThat(reading.batteryPercent()).isEqualTo(87);
        assertThat(Duration.ofNanos(System.nanoTime() - sentAt)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void invalidPayloadIsDiscardedAndLaterReadingsStillArrive() throws Exception {
        // Testa: que payloads inválidos são descartados e que as leituras seguintes continuam a chegar.
        // Como: publica um JSON mal formado, uma bateria de 101 e depois uma leitura válida do EB-002.
        // Espera: só chega a leitura do EB-002 e a fila de recebidos fica vazia a seguir.
        publish("EB-009", "not-json");
        publish("EB-009", TelemetrySamples.VALID.replace("\"batteryPercent\":87", "\"batteryPercent\":101"));
        publish("EB-002", TelemetrySamples.VALID.replace("EB-001", "EB-002"));

        var reading= RECEIVED.poll(5, TimeUnit.SECONDS);
        assertThat(reading).isNotNull();
        assertThat(reading.vehicleId()).isEqualTo("EB-002");
        assertThat(RECEIVED).isEmpty();
    }

    @Test
    void failingHandlerDoesNotStopTheAdapter() throws Exception {
        // Testa: que um handler que falha não para o adaptador, que continua a receber as leituras seguintes.
        // Como: arma o handler para falhar uma vez, publica leituras de EB-003 e EB-004 e espera pela segunda.
        // Espera: a leitura recebida é a do EB-004.
        FAIL_NEXT.set(true);
        publish("EB-003", TelemetrySamples.VALID.replace("EB-001", "EB-003"));
        publish("EB-004", TelemetrySamples.VALID.replace("EB-001", "EB-004"));

        var reading= RECEIVED.poll(5, TimeUnit.SECONDS);
        assertThat(reading).isNotNull();
        assertThat(reading.vehicleId()).isEqualTo("EB-004");
    }

    @Test
    void optimisticLockFailureIsRetriedAndTheReadingIsHandled() throws Exception {
        // Testa: uma falha de bloqueio otimista é repetida e a leitura conta como tratada na tentativa seguinte.
        // Como: arma o handler para lançar ObjectOptimisticLockingFailureException duas vezes e publica uma leitura de EB-005.
        // Espera: o handler é chamado três vezes e a leitura chega à fila de tratados.
        LOCK_FAILURES.set(2);

        publish("EB-005", TelemetrySamples.VALID.replace("EB-001", "EB-005"));

        var reading= RECEIVED.poll(5, TimeUnit.SECONDS);
        assertThat(reading).isNotNull();
        assertThat(reading.vehicleId()).isEqualTo("EB-005");
        assertThat(CALLS.get()).isEqualTo(3);
    }

    @Test
    void optimisticLockFailuresGiveUpAfterThreeAttemptsAndLaterReadingsStillArrive() throws Exception {
        // Testa: depois de três falhas de bloqueio otimista a leitura é abandonada e as seguintes continuam a chegar.
        // Como: arma o handler para falhar sempre três vezes, publica uma leitura de EB-006 e depois uma de EB-007.
        // Espera: o handler é chamado três vezes para EB-006 e a leitura recebida é a de EB-007.
        LOCK_FAILURES.set(3);

        publish("EB-006", TelemetrySamples.VALID.replace("EB-001", "EB-006"));
        publish("EB-007", TelemetrySamples.VALID.replace("EB-001", "EB-007"));

        var reading= RECEIVED.poll(5, TimeUnit.SECONDS);
        assertThat(reading).isNotNull();
        assertThat(reading.vehicleId()).isEqualTo("EB-007");
        assertThat(CALLS.get()).isEqualTo(4);
    }

    private static void publish(String vehicleId, String payload) throws Exception {
        var message= new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
        message.setQos(1);
        publisher.publish("penedomove/telemetry/" + vehicleId, message);
    }

    private static String brokerUrl() {
        return "tcp://" + MOSQUITTO.getHost() + ":" + MOSQUITTO.getMappedPort(1883);
    }

    @TestConfiguration
    static class CapturingHandlerConfig {

        @Bean
        @Primary
        TelemetryHandler capturingHandler() {
            return reading -> {
                CALLS.incrementAndGet();
                if (FAIL_NEXT.getAndSet(false)) {
                    throw new IllegalStateException("handler failure on purpose");
                }
                if (LOCK_FAILURES.get() > 0) {
                    LOCK_FAILURES.decrementAndGet();
                    throw new ObjectOptimisticLockingFailureException("vehicle", reading.vehicleId());
                }
                RECEIVED.add(reading);
            };
        }
    }
}
