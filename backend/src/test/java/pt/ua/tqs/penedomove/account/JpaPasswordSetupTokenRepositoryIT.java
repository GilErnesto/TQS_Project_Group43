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
        // Testa: que um token de definição de password é encontrado pelo hash e que replace o atualiza.
        // Como: grava uma conta pendente, adiciona um token com o hash de "raw-token" e substitui-o marcado como usado.
        // Espera: a pesquisa pelo hash devolve o token com used verdadeiro e outro hash não devolve nada.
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
