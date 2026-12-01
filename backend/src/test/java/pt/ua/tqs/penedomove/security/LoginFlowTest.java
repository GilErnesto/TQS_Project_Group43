package pt.ua.tqs.penedomove.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;

@SpringBootTest
@AutoConfigureMockMvc
class LoginFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    private Account account(String email, String password, Role role) {
        var account= new Account(UUID.randomUUID().toString(), "Someone", email, encoder.encode(password), role, null, AccountStatus.ACTIVE);
        accounts.add(account);
        return account;
    }

    private MockHttpSession login(String email, String password) throws Exception {
        var result= mvc.perform(loginRequest(email, password)).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private static MockHttpServletRequestBuilder loginRequest(String email, String password) {
        return post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
    }

    @Test
    void loginCreatesASessionThatReachesTheRolesArea() throws Exception {
        account("tech@example.com", "correct-horse", Role.TECHNICIAN);

        mvc.perform(loginRequest("tech@example.com", "correct-horse"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("tech@example.com"))
                .andExpect(jsonPath("$.role").value("TECHNICIAN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        var session= login("tech@example.com", "correct-horse");
        assertThat(session).isNotNull();
        mvc.perform(get("/api/technician/alerts").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/area").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void loginIgnoresEmailCase() throws Exception {
        account("case@example.com", "correct-horse", Role.USER);

        mvc.perform(loginRequest("CASE@Example.com", "correct-horse")).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndUnknownEmailGetTheSameUnauthorizedAnswer() throws Exception {
        account("wrong@example.com", "correct-horse", Role.USER);

        for (var attempt : new String[][] {{"wrong@example.com", "bad-password"}, {"none@example.com", "correct-horse"}}) {
            var result= mvc.perform(loginRequest(attempt[0], attempt[1]))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password"))
                    .andReturn();
            assertThat(result.getRequest().getSession(false)).isNull();
        }
    }

    @Test
    void blankCredentialsAreABadRequest() throws Exception {
        mvc.perform(loginRequest("", "")).andExpect(status().isBadRequest());
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        account("out@example.com", "correct-horse", Role.TECHNICIAN);
        var session= login("out@example.com", "correct-horse");
        mvc.perform(get("/api/technician/alerts").session(session)).andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout").with(csrf()).session(session)).andExpect(status().isOk());

        mvc.perform(get("/api/technician/alerts").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void seededAdminCanLogIn() throws Exception {
        mvc.perform(loginRequest("admin", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void onlyAnAdminCanChangeRolesAndTheChangeIsRecorded() throws Exception {
        var target= account("target@example.com", "correct-horse", Role.USER);
        account("plain@example.com", "correct-horse", Role.USER);
        var userSession= login("plain@example.com", "correct-horse");
        var adminSession= login("admin", "admin");
        var body= "{\"role\":\"TECHNICIAN\"}";

        mvc.perform(put("/api/admin/accounts/" + target.id() + "/role").with(csrf()).session(userSession)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        assertThat(accounts.findById(target.id()).orElseThrow().role()).isEqualTo(Role.USER);

        mvc.perform(put("/api/admin/accounts/" + target.id() + "/role").with(csrf()).session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TECHNICIAN"));
        assertThat(accounts.findById(target.id()).orElseThrow().role()).isEqualTo(Role.TECHNICIAN);

        mvc.perform(get("/api/admin/role-changes").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.accountId=='" + target.id() + "')].author").value("admin"))
                .andExpect(jsonPath("$[?(@.accountId=='" + target.id() + "')].from").value("USER"))
                .andExpect(jsonPath("$[?(@.accountId=='" + target.id() + "')].to").value("TECHNICIAN"));
    }
}
