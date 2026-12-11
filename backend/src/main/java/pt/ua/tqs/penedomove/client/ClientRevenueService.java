package pt.ua.tqs.penedomove.client;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;

/**
 * The client manager's view of what their organisation earned in a month, and what PenedoMove kept (US8.7). Months are
 * counted in Lisbon time: revenue belongs to the month it was paid in, an unpaid charge to the month it was made in.
 */
@Service
class ClientRevenueService {

    private static final Pattern MONTH= Pattern.compile("\\d{4}-\\d{2}");

    private final RevenueRepository revenue;
    private final AccountRepository accounts;
    private final Clock clock;

    ClientRevenueService(RevenueRepository revenue, AccountRepository accounts, Clock clock) {
        this.revenue= revenue;
        this.accounts= accounts;
        this.clock= clock;
    }

    /**
     * @param month the month as {@code yyyy-MM}, or null for the current month
     */
    @Transactional(readOnly= true)
    public ClientRevenue monthOf(String managerEmail, String month) {
        var clientId= accounts.findByEmail(managerEmail)
                .map(Account::clientId)
                .orElseThrow(() -> new AccessDeniedException("The account has no organisation"));
        var chosen= parse(month);
        var range= KpiPeriod.MONTH.range(chosen.atDay(1));
        var paid= revenue.paid(clientId, range.start(), range.end()).orElseThrow(ResourceNotFoundException::new);
        return ClientRevenue.of(chosen.toString(), paid, revenue.unpaid(clientId, range.start(), range.end()));
    }

    private YearMonth parse(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now(clock.withZone(KpiPeriod.ZONE));
        }
        if (!MONTH.matcher(month).matches()) {
            throw new InvalidMonthException();
        }
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new InvalidMonthException();
        }
    }
}
