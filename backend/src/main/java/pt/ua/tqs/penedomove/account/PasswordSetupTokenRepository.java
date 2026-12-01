package pt.ua.tqs.penedomove.account;

import java.util.Optional;

interface PasswordSetupTokenRepository {

    Optional<PasswordSetupToken> findByTokenHash(String tokenHash);

    void save(PasswordSetupToken token);
}
