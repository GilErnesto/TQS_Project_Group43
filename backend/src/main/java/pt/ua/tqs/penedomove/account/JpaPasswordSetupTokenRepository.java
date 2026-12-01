package pt.ua.tqs.penedomove.account;

import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JpaPasswordSetupTokenRepository implements PasswordSetupTokenRepository {

    private final PasswordSetupTokenJpaRepository tokens;
    private final EntityManager entityManager;

    JpaPasswordSetupTokenRepository(PasswordSetupTokenJpaRepository tokens, EntityManager entityManager) {
        this.tokens= tokens;
        this.entityManager= entityManager;
    }

    @Override
    public Optional<PasswordSetupToken> findByTokenHash(String tokenHash) {
        return tokens.findById(tokenHash).map(PasswordSetupTokenEntity::toDomain);
    }

    @Override
    @Transactional
    public void add(PasswordSetupToken token) {
        entityManager.persist(PasswordSetupTokenEntity.of(token));
        entityManager.flush();
    }

    @Override
    @Transactional
    public void replace(PasswordSetupToken token) {
        tokens.saveAndFlush(PasswordSetupTokenEntity.of(token));
    }
}
