package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class InMemoryPasswordSetupTokenRepositoryTest {

    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");

    @Test
    void savedTokenIsFoundByItsHashAndSaveReplacesIt() {
        var repository= new InMemoryPasswordSetupTokenRepository();

        repository.save(new PasswordSetupToken("h1", "a1", T, false));
        repository.save(new PasswordSetupToken("h1", "a1", T, true));

        assertThat(repository.findByTokenHash("h1")).contains(new PasswordSetupToken("h1", "a1", T, true));
        assertThat(repository.findByTokenHash("zzz")).isEmpty();
    }

    @Test
    void hashingIsStableHexAndDiffersPerToken() {
        assertThat(TokenHash.of("abc")).isEqualTo(TokenHash.of("abc")).hasSize(64).matches("[0-9a-f]+");
        assertThat(TokenHash.of("abc")).isNotEqualTo(TokenHash.of("abd"));
    }
}
