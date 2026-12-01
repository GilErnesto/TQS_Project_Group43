package pt.ua.tqs.penedomove.account;

import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
class RoleChangeService {

    private static final Logger LOG= LoggerFactory.getLogger(RoleChangeService.class);

    private final AccountRepository repository;
    private final RoleChangeLog log;
    private final Clock clock;

    RoleChangeService(AccountRepository repository, RoleChangeLog log, Clock clock) {
        this.repository= repository;
        this.log= log;
        this.clock= clock;
    }

    Account changeRole(String accountId, Role newRole, String author) {
        var account= repository.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
        if (account.role() == newRole) {
            return account;
        }
        var updated= new Account(account.id(), account.name(), account.email(), account.passwordHash(), newRole, account.clientId(), account.status());
        repository.replace(updated);
        var change= new RoleChange(accountId, account.role(), newRole, author, clock.instant());
        log.record(change);
        LOG.info("Role change account={} from={} to={} by={} at={}",
                accountId, change.from(), change.to(), author, change.at());
        return updated;
    }

    List<RoleChange> changes() {
        return log.all();
    }
}
