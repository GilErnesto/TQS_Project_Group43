package pt.ua.tqs.penedomove.organisation;

import java.math.BigDecimal;

public record ClientDetails(
        String id,
        String name,
        ClientType type,
        BigDecimal slaAvailabilityTargetPct,
        BigDecimal slaTicketTargetPct,
        BigDecimal commissionPct) {

    public static ClientDetails of(String id, ClientTerms terms) {
        return new ClientDetails(id, terms.name(), terms.type(), terms.slaAvailabilityTargetPct(),
                terms.slaTicketTargetPct(), terms.commissionPct());
    }

    public ClientTerms terms() {
        return new ClientTerms(name, type, slaAvailabilityTargetPct, slaTicketTargetPct, commissionPct);
    }
}
