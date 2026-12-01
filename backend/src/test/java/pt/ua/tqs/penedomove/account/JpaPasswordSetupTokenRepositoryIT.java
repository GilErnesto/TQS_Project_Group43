package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static pt.ua.tqs.penedomove.testdata.Fixtures.uuid;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JpaPasswordSetupTokenRepositoryIT {

    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");

    @Autowired
    private PasswordSetupTokenRepository tokens;

    @Autowired
    private AccountRepository accounts;

    @Test
    void addedTokenIsFoundByItsHashAndReplaceUpdatesIt() {
        var accountId= uuid();
        accounts.add(new Account(accountId, "Sofia", "token-repo@example.com", null, Role.TECHNICIAN, null,
                AccountStatus.PENDING_PASSWORD));
        var hash= TokenHash.of("raw-token");

        tokens.add(new PasswordSetupToken(hash, accountId, T, false));
        tokens.replace(new PasswordSetupToken(hash, accountId, T, true));

        assertThat(tokens.findByTokenHash(hash)).contains(new PasswordSetupToken(hash, accountId, T, true));
        assertThat(tokens.findByTokenHash(TokenHash.of("other"))).isEmpty();
    }
}
