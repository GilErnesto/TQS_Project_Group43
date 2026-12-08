package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FareTest {

    private static final Instant START= Instant.parse("2026-12-06T10:00:00Z");
    private static final Duration GRACE= Duration.ofMinutes(10);
    private static final BigDecimal PRICE= new BigDecimal("0.15");
    private static final BigDecimal OVERTIME= new BigDecimal("0.40");

    private static Fare fare(Duration used) {
        return Fare.of(START, START.plus(used), 120, GRACE, PRICE, OVERTIME);
    }

    @Test
    void aTripWithinTheMaximumIsChargedAtTheTariff() {
        // Testa: viagem dentro da duração máxima.
        // Como: 30 minutos a 0.15 €/min, máximo 120 min.
        // Espera: 30 min faturados, sem tempo extra, 4.50 €; o recibo guarda a tarifa e a taxa extra.
        var fare= fare(Duration.ofMinutes(30));

        assertThat(fare.billedMinutes()).isEqualTo(30);
        assertThat(fare.overtimeMinutes()).isZero();
        assertThat(fare.normalAmount()).isEqualByComparingTo("4.50");
        assertThat(fare.overtimeAmount()).isEqualByComparingTo("0.00");
        assertThat(fare.finalAmount()).isEqualByComparingTo("4.50");
        assertThat(fare.pricePerMinute()).isEqualByComparingTo("0.15");
        assertThat(fare.overtimeRatePerMinute()).isEqualByComparingTo("0.40");
    }

    @ParameterizedTest
    @CsvSource({
        "PT1S, 1",
        "PT59S, 1",
        "PT60S, 1",
        "PT61S, 2",
        "PT0S, 1"
    })
    void everyStartedMinuteIsBilled(Duration used, int minutes) {
        // Testa: arredondamento dos minutos.
        // Como: viagens de 0 s a 61 s.
        // Espera: cada minuto começado conta, e uma viagem conta pelo menos 1 minuto.
        assertThat(fare(used).billedMinutes()).isEqualTo(minutes);
    }

    @Test
    void theGracePeriodIsChargedAtTheNormalTariff() {
        // Testa: BR2, os 10 min de tolerância depois do máximo pagam a tarifa normal.
        // Como: 130 minutos (120 + 10).
        // Espera: sem tempo extra; 130 x 0.15 = 19.50 €.
        var fare= fare(Duration.ofMinutes(130));

        assertThat(fare.overtimeMinutes()).isZero();
        assertThat(fare.finalAmount()).isEqualByComparingTo("19.50");
    }

    @Test
    void minutesBeyondTheGracePeriodAreChargedAtTheOvertimeRate() {
        // Testa: BR2, o tempo além do máximo e da tolerância.
        // Como: 135 minutos; máximo 120 + 10 de tolerância.
        // Espera: 5 min de tempo extra a 0.40 € = 2.00 €, mais 130 x 0.15 = 19.50 €, total 21.50 €.
        var fare= fare(Duration.ofMinutes(135));

        assertThat(fare.billedMinutes()).isEqualTo(135);
        assertThat(fare.overtimeMinutes()).isEqualTo(5);
        assertThat(fare.normalAmount()).isEqualByComparingTo("19.50");
        assertThat(fare.overtimeAmount()).isEqualByComparingTo("2.00");
        assertThat(fare.finalAmount()).isEqualByComparingTo("21.50");
    }

    @Test
    void amountsAreRoundedToCents() {
        // Testa: valores com mais de duas casas decimais.
        // Como: tarifa 0.333 €/min durante 1 minuto.
        // Espera: 0.33 €.
        var fare= Fare.of(START, START.plusSeconds(60), 120, GRACE, new BigDecimal("0.333"), OVERTIME);

        assertThat(fare.finalAmount()).isEqualByComparingTo("0.33");
        assertThat(fare.finalAmount().scale()).isEqualTo(2);
    }
}
