package pt.ua.tqs.penedomove.account;

import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class RoleChangeService {

    private static final Logger LOG= LoggerFactory.getLogger(RoleChangeService.class);

    private final AccountRepository repository;
    private final RoleChangeRepository log;
    private final Clock clock;

    RoleChangeService(AccountRepository repository, RoleChangeRepository log, Clock clock) {
        this.repository= repository;
        this.log= log;
        this.clock= clock;
    }

    @Transactional
    Account changeRole(String accountId, Role newRole, String author) {
        var account= repository.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
        if (account.email().equals(author)) {
            throw new SelfRoleChangeException();
        }
        if (account.role() == newRole) {
            return account;
        }
        if (newRole == Role.CLIENT_MANAGER && account.clientId() == null) {
            throw new InvalidStaffAccountException("A client manager must be linked to a client");
        }
        var clientId= newRole == Role.CLIENT_MANAGER ? account.clientId() : null;
        var updated= new Account(account.id(), account.name(), account.email(), account.passwordHash(), newRole, clientId, account.status());
        repository.replace(updated);
        var change= new RoleChange(accountId, account.role(), newRole, author, clock.instant());
        log.record(change);
        LOG.info("Role change account={} from={} to={} by={} at={}",
                account.id(), change.from(), change.to(), author, change.at());
        return updated;
    }

    List<RoleChange> changes() {
        return log.all();
    }
}
