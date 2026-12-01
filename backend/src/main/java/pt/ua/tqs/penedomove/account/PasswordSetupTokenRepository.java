package pt.ua.tqs.penedomove.account;

import java.util.Optional;

interface PasswordSetupTokenRepository {

    Optional<PasswordSetupToken> findByTokenHash(String tokenHash);

    void add(PasswordSetupToken token);

    void replace(PasswordSetupToken token);
}
