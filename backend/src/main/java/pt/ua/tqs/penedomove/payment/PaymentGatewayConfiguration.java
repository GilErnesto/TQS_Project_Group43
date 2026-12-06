package pt.ua.tqs.penedomove.payment;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Chooses the {@link PaymentGateway} adapter from {@code penedomove.payment.gateway}. Only {@value #SIMULATED} exists
 * for now; any other value stops the application at startup with a message that says so, instead of a missing-bean
 * error in {@link PaymentMethodService}.
 */
@Configuration(proxyBeanMethods= false)
class PaymentGatewayConfiguration {

    static final String PROPERTY= "penedomove.payment.gateway";
    static final String SIMULATED= "simulated";

    @Bean
    PaymentGateway paymentGateway(Environment environment, Clock clock) {
        var gateway= environment.getProperty(PROPERTY, SIMULATED);
        if (!SIMULATED.equals(gateway)) {
            throw new IllegalStateException("Unknown payment gateway \"%s\" in %s: only \"%s\" is available."
                    .formatted(gateway, PROPERTY, SIMULATED));
        }
        return new SimulatedPaymentGateway(clock);
    }
}
