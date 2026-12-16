package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

/**
 * What a trip costs (US8.2, BR2). Every started minute is billed. Up to the maximum duration plus the grace period,
 * minutes are charged at the tariff; the grace period itself is charged at the normal tariff. Each minute beyond it
 * is charged at the overtime rate.
 */
public record Fare(int billedMinutes, int overtimeMinutes, BigDecimal pricePerMinute, BigDecimal overtimeRatePerMinute,
        BigDecimal normalAmount, BigDecimal overtimeAmount, BigDecimal finalAmount) {

    static Fare of(Instant startedAt, Instant endedAt, int maxDurationMinutes, Duration grace, BigDecimal pricePerMinute,
            BigDecimal overtimeRatePerMinute) {
        var seconds= Math.max(0, Duration.between(startedAt, endedAt).toSeconds());
        var billed= (int) Math.max(1, (seconds + 59) / 60);
        var allowed= maxDurationMinutes + (int) grace.toMinutes();
        var overtime= Math.max(0, billed - allowed);
        var normal= money(pricePerMinute.multiply(BigDecimal.valueOf(billed - overtime)));
        var extra= money(overtimeRatePerMinute.multiply(BigDecimal.valueOf(overtime)));
        return new Fare(billed, overtime, pricePerMinute, overtimeRatePerMinute, normal, extra, normal.add(extra));
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
