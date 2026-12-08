package pt.ua.tqs.penedomove.booking;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.AccountRepository;

/**
 * The user's past trips and charges, month by month (US8.5). Months are counted in Lisbon time: a trip belongs to the
 * month it started in, a no-show fee to the month it was charged in.
 */
@Service
public class TripHistoryService {

    static final ZoneId LISBON= ZoneId.of("Europe/Lisbon");

    private final TripHistoryRepository history;
    private final AccountRepository accounts;
    private final Clock clock;

    TripHistoryService(TripHistoryRepository history, AccountRepository accounts, Clock clock) {
        this.history= history;
        this.accounts= accounts;
        this.clock= clock;
    }

    /**
     * @param month the month as {@code yyyy-MM}, or null for the current month
     */
    @Transactional(readOnly= true)
    public TripHistory monthOf(String email, String month) {
        var chosen= parse(month);
        var accountId= accounts.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."))
                .id();
        var from= chosen.atDay(1).atStartOfDay(LISBON).toInstant();
        var to= chosen.plusMonths(1).atDay(1).atStartOfDay(LISBON).toInstant();
        return TripHistory.of(chosen, history.endedTrips(accountId, from, to), history.noShowFees(accountId, from, to));
    }

    private YearMonth parse(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now(clock.withZone(LISBON));
        }
        try {
            return YearMonth.parse(month.strip());
        } catch (DateTimeParseException e) {
            throw BookingException.invalid("The month must be in the form yyyy-MM, for example 2026-12.");
        }
    }
}
