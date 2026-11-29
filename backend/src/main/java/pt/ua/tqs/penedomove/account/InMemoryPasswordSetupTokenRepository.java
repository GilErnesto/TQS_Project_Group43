package pt.ua.tqs.penedomove.account;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
class InMemoryPasswordSetupTokenRepository implements PasswordSetupTokenRepository {

    private final Map<String, PasswordSetupToken> tokens= new ConcurrentHashMap<>();

    @Override
    public Optional<PasswordSetupToken> findByTokenHash(String tokenHash) {
        return Optional.ofNullable(tokens.get(tokenHash));
    }

    @Override
    public void save(PasswordSetupToken token) {
        tokens.put(token.tokenHash(), token);
    }
}
