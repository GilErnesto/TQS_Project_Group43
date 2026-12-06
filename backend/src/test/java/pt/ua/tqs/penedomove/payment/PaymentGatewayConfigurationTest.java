package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PaymentGatewayConfigurationTest {

    private final ApplicationContextRunner context= new ApplicationContextRunner()
            .withBean(Clock.class, () -> Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC))
            .withUserConfiguration(PaymentGatewayConfiguration.class);

    @Test
    void simulatedGatewayIsTheDefault() {
        context.run(app -> assertThat(app).hasSingleBean(PaymentGateway.class)
                .getBean(PaymentGateway.class).isInstanceOf(SimulatedPaymentGateway.class));
    }

    @Test
    void simulatedGatewayIsChosenByConfiguration() {
        context.withPropertyValues("penedomove.payment.gateway=simulated")
                .run(app -> assertThat(app).getBean(PaymentGateway.class).isInstanceOf(SimulatedPaymentGateway.class));
    }

    @ParameterizedTest
    @ValueSource(strings= {"stripe", "Simulated", "paypal"})
    void anyOtherGatewayStopsTheApplicationWithAClearMessage(String gateway) {
        context.withPropertyValues("penedomove.payment.gateway=" + gateway)
                .run(app -> assertThat(app).hasFailed().getFailure()
                        .rootCause()
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessage("Unknown payment gateway \"" + gateway
                                + "\" in penedomove.payment.gateway: only \"simulated\" is available."));
    }
}
