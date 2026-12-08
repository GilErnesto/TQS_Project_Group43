package pt.ua.tqs.penedomove.booking;

import java.math.BigDecimal;

/** The rules of use a client set: maximum trip duration, overtime rate and no-show fee (US8.6). */
public record RuleSet(String id, String clientId, int maxDurationMinutes, BigDecimal overtimeRatePerMinute,
        BigDecimal noShowFee) {
}
