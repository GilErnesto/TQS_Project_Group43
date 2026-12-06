package pt.ua.tqs.penedomove.organisation;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ClientTerms(
        String name,
        ClientType type,
        BigDecimal slaAvailabilityTargetPct,
        BigDecimal slaTicketTargetPct,
        BigDecimal commissionPct) {

    public ClientTerms {
        slaAvailabilityTargetPct= twoDecimals(slaAvailabilityTargetPct);
        slaTicketTargetPct= twoDecimals(slaTicketTargetPct);
        commissionPct= twoDecimals(commissionPct);
    }

    private static BigDecimal twoDecimals(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }
}
