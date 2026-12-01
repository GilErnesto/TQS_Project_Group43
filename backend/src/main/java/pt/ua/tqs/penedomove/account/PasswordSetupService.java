package pt.ua.tqs.penedomove.account;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class PasswordSetupService {

    private final AccountRepository accounts;
    private final PasswordSetupTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final int minimumPasswordLength;

    PasswordSetupService(
            AccountRepository accounts,
            PasswordSetupTokenRepository tokens,
            PasswordEncoder passwordEncoder,
            Clock clock,
            @Value("${penedomove.account.min-password-length:8}") int minimumPasswordLength) {
        this.accounts= accounts;
        this.tokens= tokens;
        this.passwordEncoder= passwordEncoder;
        this.clock= clock;
        this.minimumPasswordLength= minimumPasswordLength;
    }

    PasswordSetupInfo info(String token) {
        var account= pendingAccount(storedToken(token));
        return new PasswordSetupInfo(account.name(), account.email());
    }

    synchronized void setPassword(String token, String password) {
        var stored= storedToken(token);
        var account= pendingAccount(stored);
        if (password.length() < minimumPasswordLength) {
            throw new WeakPasswordException(minimumPasswordLength);
        }
        accounts.replace(new Account(
                account.id(), account.name(), account.email(), passwordEncoder.encode(password), account.role(),
                account.clientId(), AccountStatus.ACTIVE));
        tokens.replace(new PasswordSetupToken(stored.tokenHash(), stored.accountId(), stored.expiresAt(), true));
    }

    private PasswordSetupToken storedToken(String token) {
        var stored= tokens.findByTokenHash(TokenHash.of(token)).orElseThrow(PasswordSetupTokenNotFoundException::new);
        if (stored.used() || clock.instant().isAfter(stored.expiresAt())) {
            throw new PasswordSetupTokenExpiredException();
        }
        return stored;
    }

    private Account pendingAccount(PasswordSetupToken stored) {
        return accounts.findById(stored.accountId())
                .filter(account -> account.status() == AccountStatus.PENDING_PASSWORD)
                .orElseThrow(PasswordSetupTokenExpiredException::new);
    }
}
