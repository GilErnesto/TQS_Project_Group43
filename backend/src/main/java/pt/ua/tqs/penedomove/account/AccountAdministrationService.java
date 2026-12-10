package pt.ua.tqs.penedomove.account;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.mail.Email;
import pt.ua.tqs.penedomove.mail.EmailSender;
import pt.ua.tqs.penedomove.resident.ResidentService;

@Service
class AccountAdministrationService {

    private static final SecureRandom RANDOM= new SecureRandom();

    private final AccountRepository accounts;
    private final PasswordSetupTokenRepository tokens;
    private final EmailSender mailer;
    private final ResidentService residents;
    private final Clock clock;
    private final String linkBaseUrl;
    private final Duration tokenTtl;

    AccountAdministrationService(
            AccountRepository accounts,
            PasswordSetupTokenRepository tokens,
            EmailSender mailer,
            ResidentService residents,
            Clock clock,
            @Value("${penedomove.mail.link-base-url:http://localhost:5173}") String linkBaseUrl,
            @Value("${penedomove.account.password-setup-ttl:24h}") Duration tokenTtl) {
        this.accounts= accounts;
        this.tokens= tokens;
        this.mailer= mailer;
        this.residents= residents;
        this.clock= clock;
        this.linkBaseUrl= linkBaseUrl;
        this.tokenTtl= tokenTtl;
    }

    Account createStaffAccount(String name, String email, Role role, String clientId) {
        if (role != Role.CLIENT_MANAGER && role != Role.TECHNICIAN) {
            throw new InvalidStaffAccountException("Only client manager and technician accounts can be created here");
        }
        var hasClient= clientId != null && !clientId.isBlank();
        if (role == Role.CLIENT_MANAGER) {
            if (!hasClient) {
                throw new InvalidStaffAccountException("A client manager must be linked to a client");
            }
            residents.requireClient(clientId);
        } else if (hasClient) {
            throw new InvalidStaffAccountException("A technician cannot belong to a client");
        }
        var normalizedEmail= email.trim().toLowerCase(Locale.ROOT);
        var account= new Account(
                UUID.randomUUID().toString(), name, normalizedEmail, null, role,
                hasClient ? clientId : null, AccountStatus.PENDING_PASSWORD);
        if (!accounts.add(account)) {
            throw new EmailAlreadyRegisteredException(normalizedEmail);
        }
        sendPasswordSetupEmail(account);
        return account;
    }

    List<Account> accounts(Role role) {
        return accounts.findAll().stream().filter(account -> role == null || account.role() == role).toList();
    }

    Account deactivate(String accountId, String authorEmail) {
        var account= accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
        if (account.email().equals(authorEmail)) {
            throw new SelfDeactivationException();
        }
        if (account.status() == AccountStatus.DEACTIVATED) {
            return account;
        }
        var deactivated= new Account(
                account.id(), account.name(), account.email(), account.passwordHash(), account.role(),
                account.clientId(), AccountStatus.DEACTIVATED);
        accounts.replace(deactivated);
        return deactivated;
    }

    private void sendPasswordSetupEmail(Account account) {
        var bytes= new byte[32];
        RANDOM.nextBytes(bytes);
        var token= Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.add(new PasswordSetupToken(TokenHash.of(token), account.id(), clock.instant().plus(tokenTtl), false));
        var body= "Hello %s,%nAn administrator created a PenedoMove account for you.%nSet your password: %s/set-password?token=%s%nThe link works once and expires in %d hours."
                .formatted(account.name(), linkBaseUrl, token, tokenTtl.toHours());
        mailer.send(new Email(account.email(), "Set your PenedoMove password", body));
    }
}
