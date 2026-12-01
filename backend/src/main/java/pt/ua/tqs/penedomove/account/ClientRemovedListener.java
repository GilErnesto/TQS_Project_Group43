package pt.ua.tqs.penedomove.account;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.organisation.ClientRemoved;

@Component
class ClientRemovedListener {

    private final AccountRepository accounts;

    ClientRemovedListener(AccountRepository accounts) {
        this.accounts= accounts;
    }

    @EventListener
    void on(ClientRemoved event) {
        accounts.findByClientId(event.clientId()).stream()
                .filter(account -> account.role() == Role.CLIENT_MANAGER)
                .filter(account -> account.status() != AccountStatus.DEACTIVATED)
                .map(account -> new Account(account.id(), account.name(), account.email(), account.passwordHash(),
                        account.role(), account.clientId(), AccountStatus.DEACTIVATED))
                .forEach(accounts::replace);
    }
}
