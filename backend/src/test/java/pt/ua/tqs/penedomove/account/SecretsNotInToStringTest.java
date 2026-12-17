package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SecretsNotInToStringTest {

    private static final String PASSWORD= "S3cret-passw0rd!";

    @Test
    void aLoginRequestKeepsThePasswordOutOfItsText() {
        // Testa: o texto de um LoginRequest, que aparece quando alguém o regista nos logs.
        // Como: cria o pedido com uma password reconhecível e pede o toString.
        // Espera: o email aparece e a password não.
        var text= new LoginRequest("ana@example.com", PASSWORD).toString();

        assertThat(text).contains("ana@example.com").doesNotContain(PASSWORD);
    }

    @Test
    void aRegistrationRequestKeepsThePasswordOutOfItsText() {
        // Testa: o texto de um RegistrationRequest.
        // Como: cria o pedido com uma password reconhecível e pede o toString.
        // Espera: o email aparece e a password não.
        var text= new RegistrationRequest("Ana", "ana@example.com", PASSWORD, true, null).toString();

        assertThat(text).contains("ana@example.com").doesNotContain(PASSWORD);
    }

    @Test
    void aPasswordSetupRequestKeepsTheTokenAndThePasswordOutOfItsText() {
        // Testa: o texto de um PasswordSetupRequest, que leva o token do convite.
        // Como: cria o pedido com token e password reconhecíveis e pede o toString.
        // Espera: nenhum dos dois aparece.
        var text= new PasswordSetupRequest("token-of-the-invite", PASSWORD).toString();

        assertThat(text).doesNotContain(PASSWORD).doesNotContain("token-of-the-invite");
    }

    @Test
    void anAccountKeepsThePasswordHashOutOfItsText() {
        // Testa: o texto de uma Account, que leva o hash da password.
        // Como: cria a conta com um hash reconhecível e pede o toString.
        // Espera: o email aparece e o hash não.
        var text= new Account("a1", "Ana", "ana@example.com", "$2a$10$hash-of-the-password", Role.USER, null,
                AccountStatus.ACTIVE).toString();

        assertThat(text).contains("ana@example.com").doesNotContain("$2a$10$hash-of-the-password");
    }
}
