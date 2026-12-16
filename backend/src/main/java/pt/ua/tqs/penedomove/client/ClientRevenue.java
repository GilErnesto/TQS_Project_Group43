package pt.ua.tqs.penedomove.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import pt.ua.tqs.penedomove.payment.ChargeKind;
import pt.ua.tqs.penedomove.payment.ChargeStatus;

/**
 * What an organisation earned in a month (US8.7). The paid charges carry PenedoMove's commission; the unpaid ones are
 * listed apart and carry none.
 *
 * @param month         as {@code yyyy-MM}
 * @param commissionPct the organisation's commission today; each charge keeps the one it was recorded with
 */
record ClientRevenue(
        String month,
        BigDecimal commissionPct,
        long paidCharges,
        BigDecimal totalCharged,
        BigDecimal commission,
        BigDecimal net,
        BigDecimal unpaidTotal,
        List<UnpaidCharge> unpaid) {

    /** The recorded revenue of the paid charges, commission included. */
    record Paid(BigDecimal commissionPct, long charges, BigDecimal gross, BigDecimal commission, BigDecimal net) {
    }

    /** A trip or no-show fee the user has not paid; says nothing about who the user is. */
    record UnpaidCharge(
            String id, ChargeKind kind, String vehicleCode, Instant chargedAt, BigDecimal amount, ChargeStatus status) {
    }

    static ClientRevenue of(String month, Paid paid, List<UnpaidCharge> unpaid) {
        var owed= unpaid.stream().map(UnpaidCharge::amount).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        return new ClientRevenue(month, paid.commissionPct(), paid.charges(), paid.gross(), paid.commission(), paid.net(),
                owed, unpaid);
    }
}
