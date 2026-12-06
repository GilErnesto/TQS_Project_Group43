package pt.ua.tqs.penedomove.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.resident.UnknownClientException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(AccountController.class)
@Import(SecurityConfig.class)
class AccountControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrationService service;

    @Test
    void validRegistrationCreatesTheAccountWithoutExposingThePassword() throws Exception {
        // Testa: que um registo válido cria a conta sem expor a palavra-passe nem o hash.
        // Como: o serviço mockado devolve a conta a1 com hash "$2a$secret" para Emma Clarke; faz POST com termos aceites.
        // Espera: HTTP 201 com id, name, email e role USER, e sem "secret", password nem passwordHash no corpo.
        given(service.register("Emma Clarke", "emma@example.com", "correct-horse", null))
                .willReturn(new Account("a1", "Emma Clarke", "emma@example.com", "$2a$secret", Role.USER, null, AccountStatus.ACTIVE));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(
                        "Emma Clarke", "emma@example.com", "correct-horse", "true")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("a1"))
                .andExpect(jsonPath("$.name").value("Emma Clarke"))
                .andExpect(jsonPath("$.email").value("emma@example.com"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void blankNameIsRefused() throws Exception {
        // Testa: que um nome em branco é recusado antes de chegar ao serviço de registo.
        // Como: faz POST com nome de dois espaços e os restantes campos válidos, via o helper refused.
        // Espera: HTTP 400 com campo message e zero chamadas a register.
        refused(body("  ", "emma@example.com", "correct-horse", "true"));
    }

    @Test
    void invalidEmailsAreRefused() throws Exception {
        // Testa: que emails mal formados são recusados antes de chegar ao serviço de registo.
        // Como: repete o helper refused para cinco emails (sem arroba, "emma@", "@example.com", com espaço e vazio).
        // Espera: HTTP 400 com campo message em cada caso e zero chamadas a register.
        for (var email : new String[] {"not-an-email", "emma@", "@example.com", "emma example@x.com", ""}) {
            refused(body("Emma", email, "correct-horse", "true"));
        }
    }

    @Test
    void blankPasswordIsRefused() throws Exception {
        // Testa: que uma palavra-passe vazia é recusada antes de chegar ao serviço de registo.
        // Como: faz POST com palavra-passe vazia, email e nome válidos e termos aceites, via o helper refused.
        // Espera: HTTP 400 com campo message e zero chamadas a register.
        refused(body("Emma", "emma@example.com", "", "true"));
    }

    @Test
    void notAcceptingTheTermsIsRefused() throws Exception {
        // Testa: que o registo é recusado quando os termos não são aceites.
        // Como: faz POST com acceptedTerms a false, via o helper refused.
        // Espera: HTTP 400 com campo message e zero chamadas a register.
        refused(body("Emma", "emma@example.com", "correct-horse", "false"));
    }

    @Test
    void missingTermsFieldIsRefused() throws Exception {
        // Testa: que o registo é recusado quando o campo acceptedTerms não vem no pedido.
        // Como: faz POST com JSON de nome, email e palavra-passe, sem o campo acceptedTerms.
        // Espera: HTTP 400 com campo message e zero chamadas a register.
        refused("{\"name\":\"Emma\",\"email\":\"emma@example.com\",\"password\":\"correct-horse\"}");
    }

    @Test
    void alreadyRegisteredEmailIsConflictWithAClearMessage() throws Exception {
        // Testa: que um email já registado dá 409 com mensagem clara.
        // Como: o serviço mockado lança EmailAlreadyRegisteredException para emma@example.com; faz POST com dados válidos.
        // Espera: HTTP 409 com a mensagem "The email emma@example.com is already registered".
        given(service.register(any(), any(), any(), any())).willThrow(new EmailAlreadyRegisteredException("emma@example.com"));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(
                        "Emma", "emma@example.com", "correct-horse", "true")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The email emma@example.com is already registered"));
    }

    @Test
    void weakPasswordIsRefusedWithTheMinimumLength() throws Exception {
        // Testa: que uma palavra-passe abaixo do mínimo dá 400 com o tamanho mínimo na mensagem.
        // Como: o serviço mockado lança WeakPasswordException(8); faz POST com palavra-passe "short".
        // Espera: HTTP 400 com a mensagem "The password must have at least 8 characters".
        given(service.register(any(), any(), any(), any())).willThrow(new WeakPasswordException(8));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(
                        "Emma", "emma@example.com", "short", "true")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The password must have at least 8 characters"));
    }

    @Test
    void residentOfClientIsPassedToTheService() throws Exception {
        // Testa: que o residentOfClientId do pedido chega ao serviço de registo.
        // Como: o serviço mockado só responde para Marta, marta@example.com, correct-horse e penedo; faz POST com esses dados.
        // Espera: HTTP 201 com id a2, provando que o clientId foi passado ao serviço.
        given(service.register("Marta", "marta@example.com", "correct-horse", "penedo"))
                .willReturn(new Account("a2", "Marta", "marta@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Marta\",\"email\":\"marta@example.com\",\"password\":\"correct-horse\","
                                + "\"acceptedTerms\":true,\"residentOfClientId\":\"penedo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("a2"));
    }

    @Test
    void unknownClientIsABadRequestWithAClearMessage() throws Exception {
        // Testa: que um residentOfClientId desconhecido dá 400 com mensagem clara.
        // Como: o serviço mockado lança UnknownClientException para "zzz"; faz POST com residentOfClientId zzz.
        // Espera: HTTP 400 com a mensagem "Unknown client: zzz".
        given(service.register(any(), any(), any(), any())).willThrow(new UnknownClientException("zzz"));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Marta\",\"email\":\"marta@example.com\",\"password\":\"correct-horse\","
                                + "\"acceptedTerms\":true,\"residentOfClientId\":\"zzz\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client: zzz"));
    }

    private void refused(String json) throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        verify(service, never()).register(any(), any(), any(), any());
    }

    private static String body(String name, String email, String password, String acceptedTerms) {
        return "{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"acceptedTerms\":%s}"
                .formatted(name, email, password, acceptedTerms);
    }
}
