package pt.ua.tqs.penedomove.account;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CurrentAccountFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    private String email;
    private String id;

    private MockHttpSession logIn(Role role) throws Exception {
        email= "me-" + UUID.randomUUID() + "@penedomove.test";
        id= UUID.randomUUID().toString();
        accounts.add(new Account(id, "Emma Clarke", email, encoder.encode("correct-horse"), role, null,
                AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void theOpenSessionAnswersItsAccount() throws Exception {
        // Testa: GET /api/auth/me devolve a conta da sessão aberta, para a SPA não perder a sessão num refresh.
        // Como: cria uma conta USER, faz login real e pede /api/auth/me com a sessão.
        // Espera: 200 com id, nome, email, papel e estado, e sem a palavra-passe.
        var session= logIn(Role.USER);

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Emma Clarke"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void everyRoleCanAskForItsAccount() throws Exception {
        // Testa: /api/auth/me não pertence à área de um papel.
        // Como: faz login como técnico e pede /api/auth/me.
        // Espera: 200 com o papel TECHNICIAN.
        mvc.perform(get("/api/auth/me").session(logIn(Role.TECHNICIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TECHNICIAN"));
    }

    @Test
    void withoutASessionOrAfterLogoutTheAnswerIs401() throws Exception {
        // Testa: sem sessão não há conta.
        // Como: pede /api/auth/me sem sessão, depois faz login, logout e pede outra vez.
        // Espera: 401 nos dois casos.
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        var session= logIn(Role.USER);
        mvc.perform(post("/api/auth/logout").with(csrf()).session(session)).andExpect(status().isOk());

        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }
}
