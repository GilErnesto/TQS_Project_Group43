package pt.ua.tqs.penedomove.account;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.resident.ResidentService;

@Service
class RegistrationService {

    private final AccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final ResidentService residents;
    private final int minimumPasswordLength;
    private final Clock clock;

    RegistrationService(
            AccountRepository repository,
            PasswordEncoder passwordEncoder,
            ResidentService residents,
            @Value("${penedomove.account.min-password-length:8}") int minimumPasswordLength,
            Clock clock) {
        this.repository= repository;
        this.passwordEncoder= passwordEncoder;
        this.residents= residents;
        this.minimumPasswordLength= minimumPasswordLength;
        this.clock= clock;
    }

    Account register(String name, String email, String password, String residentOfClientId) {
        PasswordPolicy.require(password, minimumPasswordLength);
        if (residentOfClientId != null) {
            residents.requireClient(residentOfClientId);
        }
        var normalizedEmail= email.trim().toLowerCase(Locale.ROOT);
        var account= new Account(
                UUID.randomUUID().toString(), name, normalizedEmail, passwordEncoder.encode(password), Role.USER, null, AccountStatus.ACTIVE);
        if (!repository.add(account, clock.instant())) {
            throw new EmailAlreadyRegisteredException(normalizedEmail);
        }
        if (residentOfClientId != null) {
            residents.request(account.id(), residentOfClientId);
        }
        return account;
    }
}
