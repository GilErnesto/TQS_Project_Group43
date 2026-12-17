package pt.ua.tqs.penedomove.telemetry;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttActionListener;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

@Component
public class MqttTelemetryAdapter implements SmartLifecycle, MqttCallback {

    static final String TOPIC_FILTER= "penedomove/telemetry/+";
    private static final long RETRY_SECONDS= 5;
    private static final int MAX_ATTEMPTS= 3;
    private static final Logger LOG= LoggerFactory.getLogger(MqttTelemetryAdapter.class);

    private final TelemetryParser parser;
    private final TelemetryHandler handler;
    private final String brokerUrl;
    private final AtomicBoolean running= new AtomicBoolean(false);
    private final AtomicBoolean subscribed= new AtomicBoolean(false);
    private final ScheduledExecutorService retries= Executors.newSingleThreadScheduledExecutor();
    private MqttAsyncClient client;

    public MqttTelemetryAdapter(
            TelemetryParser parser,
            ObjectProvider<TelemetryHandler> handlers,
            @Value("${penedomove.mqtt.broker-url:tcp://localhost:1883}") String brokerUrl) {
        this.parser= parser;
        this.handler= handlers.getIfAvailable(LoggingTelemetryHandler::new);
        this.brokerUrl= brokerUrl;
    }

    @Override
    public void start() {
        try {
            client= new MqttAsyncClient(brokerUrl, "penedomove-backend-" + UUID.randomUUID(), new MemoryPersistence());
            client.setCallback(this);
        } catch (MqttException e) {
            throw new IllegalStateException("Invalid MQTT broker url: " + brokerUrl, e);
        }
        running.set(true);
        connect();
    }

    @Override
    public void stop() {
        running.set(false);
        subscribed.set(false);
        retries.shutdownNow();
        try {
            if (client.isConnected()) {
                client.disconnectForcibly(1000);
            }
            client.close(true);
        } catch (MqttException e) {
            LOG.warn("MQTT client did not close cleanly", e);
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    public boolean isSubscribed() {
        return subscribed.get();
    }

    private void connect() {
        var options= new MqttConnectionOptions();
        options.setAutomaticReconnect(true);
        options.setCleanStart(true);
        try {
            client.connect(options, null, listener(() -> { }, this::scheduleRetry));
        } catch (MqttException e) {
            scheduleRetry(e);
        }
    }

    private void scheduleRetry(Throwable cause) {
        if (!running.get()) {
            return;
        }
        LOG.warn("MQTT broker {} unreachable, retrying in {}s: {}", brokerUrl, RETRY_SECONDS, cause.getMessage());
        retries.schedule(this::connect, RETRY_SECONDS, TimeUnit.SECONDS);
    }

    private void subscribe() {
        try {
            client.subscribe(TOPIC_FILTER, 1, null, listener(
                    () -> {
                        subscribed.set(true);
                        LOG.info("Subscribed to {} on {}", TOPIC_FILTER, brokerUrl);
                    },
                    cause -> LOG.error("Could not subscribe to {}", TOPIC_FILTER, cause)));
        } catch (MqttException e) {
            LOG.error("Could not subscribe to {}", TOPIC_FILTER, e);
        }
    }

    @Override
    public void connectComplete(boolean reconnect, String serverUri) {
        subscribe();
    }

    @Override
    public void disconnected(MqttDisconnectResponse disconnectResponse) {
        subscribed.set(false);
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        TelemetryReading reading;
        try {
            reading= parser.parse(new String(message.getPayload(), StandardCharsets.UTF_8));
        } catch (InvalidTelemetryException e) {
            LOG.warn("Discarded telemetry on {}: {}", topic, e.getMessage());
            return;
        }
        for (var attempt= 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                handler.handle(reading);
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt == MAX_ATTEMPTS) {
                    LOG.error("Telemetry of vehicle {} dropped after {} optimistic lock failures", reading.vehicleId(), MAX_ATTEMPTS, e);
                }
            } catch (RuntimeException e) {
                LOG.error("Telemetry handler failed for vehicle {}", reading.vehicleId(), e);
                return;
            }
        }
    }

    @Override
    public void mqttErrorOccurred(MqttException exception) {
        LOG.error("MQTT client error", exception);
    }

    @Override
    public void deliveryComplete(IMqttToken token) {
    }

    @Override
    public void authPacketArrived(int reasonCode, MqttProperties properties) {
    }

    private static MqttActionListener listener(Runnable onSuccess, Consumer<Throwable> onFailure) {
        return new MqttActionListener() {
            @Override
            public void onSuccess(IMqttToken asyncActionToken) {
                onSuccess.run();
            }

            @Override
            public void onFailure(IMqttToken asyncActionToken, Throwable exception) {
                onFailure.accept(exception);
            }
        };
    }
}
