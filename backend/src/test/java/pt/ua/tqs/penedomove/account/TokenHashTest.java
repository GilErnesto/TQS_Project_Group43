package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokenHashTest {

    @Test
    void hashingIsStableHexAndDiffersPerToken() {
        // Testa: que o hash de um token é estável, hexadecimal de 64 caracteres e diferente para tokens distintos.
        // Como: chama TokenHash.of duas vezes com "abc" e uma vez com "abd", sem mocks nem base de dados.
        // Espera: os dois hashes de "abc" são iguais, com 64 caracteres hexadecimais, e o de "abd" é diferente.
        assertThat(TokenHash.of("abc")).isEqualTo(TokenHash.of("abc")).hasSize(64).matches("[0-9a-f]+");
        assertThat(TokenHash.of("abc")).isNotEqualTo(TokenHash.of("abd"));
    }
}
