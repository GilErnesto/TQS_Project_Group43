package pt.ua.tqs.penedomove.account;

import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class RegistrationService {

    private final AccountRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final int minimumPasswordLength;

    RegistrationService(
            AccountRepository repository,
            PasswordEncoder passwordEncoder,
            @Value("${penedomove.account.min-password-length:8}") int minimumPasswordLength) {
        this.repository= repository;
        this.passwordEncoder= passwordEncoder;
        this.minimumPasswordLength= minimumPasswordLength;
    }

    Account register(String name, String email, String password) {
        if (password.length() < minimumPasswordLength) {
            throw new WeakPasswordException(minimumPasswordLength);
        }
        var normalizedEmail= email.trim().toLowerCase(Locale.ROOT);
        var account= new Account(
                UUID.randomUUID().toString(), name, normalizedEmail, passwordEncoder.encode(password), Role.USER, null);
        if (!repository.add(account)) {
            throw new EmailAlreadyRegisteredException(normalizedEmail);
        }
        return account;
    }
}
