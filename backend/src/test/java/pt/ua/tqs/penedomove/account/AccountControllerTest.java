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
        refused(body("  ", "emma@example.com", "correct-horse", "true"));
    }

    @Test
    void invalidEmailsAreRefused() throws Exception {
        for (var email : new String[] {"not-an-email", "emma@", "@example.com", "emma example@x.com", ""}) {
            refused(body("Emma", email, "correct-horse", "true"));
        }
    }

    @Test
    void blankPasswordIsRefused() throws Exception {
        refused(body("Emma", "emma@example.com", "", "true"));
    }

    @Test
    void notAcceptingTheTermsIsRefused() throws Exception {
        refused(body("Emma", "emma@example.com", "correct-horse", "false"));
    }

    @Test
    void missingTermsFieldIsRefused() throws Exception {
        refused("{\"name\":\"Emma\",\"email\":\"emma@example.com\",\"password\":\"correct-horse\"}");
    }

    @Test
    void alreadyRegisteredEmailIsConflictWithAClearMessage() throws Exception {
        given(service.register(any(), any(), any(), any())).willThrow(new EmailAlreadyRegisteredException("emma@example.com"));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(
                        "Emma", "emma@example.com", "correct-horse", "true")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The email emma@example.com is already registered"));
    }

    @Test
    void weakPasswordIsRefusedWithTheMinimumLength() throws Exception {
        given(service.register(any(), any(), any(), any())).willThrow(new WeakPasswordException(8));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(
                        "Emma", "emma@example.com", "short", "true")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The password must have at least 8 characters"));
    }

    @Test
    void residentOfClientIsPassedToTheService() throws Exception {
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
