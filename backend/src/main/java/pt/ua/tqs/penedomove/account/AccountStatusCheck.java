package pt.ua.tqs.penedomove.account;

import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.security.DeactivatedAccountCheck;

@Component
class AccountStatusCheck implements DeactivatedAccountCheck {

    private final AccountRepository accounts;

    AccountStatusCheck(AccountRepository accounts) {
        this.accounts= accounts;
    }

    @Override
    public boolean isDeactivated(String username) {
        return accounts.findByEmail(username).map(account -> account.status() == AccountStatus.DEACTIVATED).orElse(false);
    }
}
