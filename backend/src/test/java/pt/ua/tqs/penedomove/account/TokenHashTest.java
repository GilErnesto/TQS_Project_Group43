package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenHashTest {

    @Test
    void hashingIsStableHexAndDiffersPerToken() {
        assertThat(TokenHash.of("abc")).isEqualTo(TokenHash.of("abc")).hasSize(64).matches("[0-9a-f]+");
        assertThat(TokenHash.of("abc")).isNotEqualTo(TokenHash.of("abd"));
    }
}
