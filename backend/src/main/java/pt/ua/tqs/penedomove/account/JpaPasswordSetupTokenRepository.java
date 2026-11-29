package pt.ua.tqs.penedomove.account;

import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class JpaPasswordSetupTokenRepository implements PasswordSetupTokenRepository {

    private final PasswordSetupTokenJpaRepository tokens;

    JpaPasswordSetupTokenRepository(PasswordSetupTokenJpaRepository tokens) {
        this.tokens= tokens;
    }

    @Override
    public Optional<PasswordSetupToken> findByTokenHash(String tokenHash) {
        return tokens.findById(tokenHash).map(PasswordSetupTokenEntity::toDomain);
    }

    @Override
    public void save(PasswordSetupToken token) {
        tokens.saveAndFlush(PasswordSetupTokenEntity.of(token));
    }
}
