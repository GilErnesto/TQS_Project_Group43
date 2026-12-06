package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the application's payment gateway with a {@link RecordingPaymentGateway}; import it where needed. */
@TestConfiguration(proxyBeanMethods= false)
public class RecordingPaymentGatewayConfiguration {

    @Bean
    @Primary
    RecordingPaymentGateway recordingPaymentGateway(Clock clock) {
        return new RecordingPaymentGateway(new SimulatedPaymentGateway(clock));
    }
}
