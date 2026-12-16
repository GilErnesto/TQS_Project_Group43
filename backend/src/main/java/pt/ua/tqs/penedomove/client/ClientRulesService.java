package pt.ua.tqs.penedomove.client;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;

/**
 * The client manager's view and change of their organisation's rules (US8.6). A change takes effect at once for new
 * bookings and trips; the ones already made keep the rules they were made with (BR16).
 */
@Service
public class ClientRulesService {

    static final int MAX_DURATION_LIMIT= 24 * 60;
    private static final BigDecimal MONEY_LIMIT= new BigDecimal("1000000");

    private final RuleSetRepository ruleSets;
    private final AccountRepository accounts;
    private final Clock clock;

    ClientRulesService(RuleSetRepository ruleSets, AccountRepository accounts, Clock clock) {
        this.ruleSets= ruleSets;
        this.accounts= accounts;
        this.clock= clock;
    }

    @Transactional(readOnly= true)
    public ClientRules rules(String managerEmail) {
        return ruleSets.current(managerOf(managerEmail).clientId()).orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public ClientRules replace(String managerEmail, ClientRulesRequest request) {
        var manager= managerOf(managerEmail);
        var now= clock.instant().truncatedTo(ChronoUnit.MICROS);
        var rules= validated(request, now);
        ruleSets.lockCurrent(manager.clientId()).ifPresent(id -> ruleSets.close(id, now));
        ruleSets.add(manager.clientId(), rules, manager.id());
        return ruleSets.current(manager.clientId()).orElseThrow();
    }

    private static ClientRules validated(ClientRulesRequest request, Instant now) {
        if (request == null) {
            throw new InvalidRulesException("The rules are required.");
        }
        var max= request.maxDurationMinutes();
        if (max == null || max < 1 || max > MAX_DURATION_LIMIT) {
            throw new InvalidRulesException("The maximum duration must be between 1 and %d minutes.".formatted(MAX_DURATION_LIMIT));
        }
        money(request.overtimeRatePerMinute(), "The overtime rate per minute");
        money(request.noShowFee(), "The no-show fee");
        var rates= request.rates();
        if (rates == null || rates.isEmpty()) {
            throw new InvalidRulesException("Let at least one user profile use one vehicle type.");
        }
        var seen= new HashSet<String>();
        for (var rate : rates) {
            if (rate == null || rate.vehicleType() == null || rate.userProfile() == null) {
                throw new InvalidRulesException("Each rate needs a vehicle type and a user profile.");
            }
            money(rate.pricePerMinute(), "The price per minute of %s for %s".formatted(rate.vehicleType(), rate.userProfile()));
            if (!seen.add(rate.vehicleType() + "/" + rate.userProfile())) {
                throw new InvalidRulesException("%s for %s has more than one rate.".formatted(rate.vehicleType(), rate.userProfile()));
            }
        }
        return new ClientRules(now, max, request.overtimeRatePerMinute(), request.noShowFee(), List.copyOf(rates));
    }

    private static void money(BigDecimal value, String what) {
        if (value == null || value.signum() < 0 || value.scale() > 2 || value.compareTo(MONEY_LIMIT) >= 0) {
            throw new InvalidRulesException(what + " must be an amount of euros from 0 up to 2 decimal places.");
        }
    }

    private Account managerOf(String email) {
        return accounts.findByEmail(email)
                .filter(account -> account.clientId() != null)
                .orElseThrow(() -> new AccessDeniedException("The account has no organisation"));
    }
}
