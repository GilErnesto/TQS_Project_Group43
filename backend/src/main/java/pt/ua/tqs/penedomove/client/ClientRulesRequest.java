package pt.ua.tqs.penedomove.client;

import java.math.BigDecimal;
import java.util.List;

/** The new rules a client manager sends; see {@link ClientRules}. Nulls are refused by the service with a message. */
public record ClientRulesRequest(
        Integer maxDurationMinutes,
        BigDecimal overtimeRatePerMinute,
        BigDecimal noShowFee,
        List<ClientRules.Rate> rates) {
}
