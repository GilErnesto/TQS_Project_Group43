package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RegistrationFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository repository;

    @Test
    void registrationCreatesAUserAccountAndTheSameEmailIsThenRefused() throws Exception {
        mvc.perform(register("flow1@example.com", "correct-horse", true))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));
        assertThat(repository.findByEmail("flow1@example.com")).isPresent();

        mvc.perform(register("FLOW1@example.com", "other-password", true))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The email flow1@example.com is already registered"));
    }

    @Test
    void refusedTermsCreateNoAccountAndALaterRegistrationWorks() throws Exception {
        mvc.perform(register("flow2@example.com", "correct-horse", false)).andExpect(status().isBadRequest());
        assertThat(repository.findByEmail("flow2@example.com")).isEmpty();

        mvc.perform(register("flow2@example.com", "correct-horse", true)).andExpect(status().isCreated());
    }

    @Test
    void roleAndOrganisationInTheRequestAreIgnored() throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Eve\",\"email\":\"flow5@example.com\",\"password\":\"correct-horse\","
                                + "\"acceptedTerms\":true,\"role\":\"CLIENT_MANAGER\",\"clientId\":\"A\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));

        var stored= repository.findByEmail("flow5@example.com").orElseThrow();
        assertThat(stored.role()).isEqualTo(Role.USER);
        assertThat(stored.clientId()).isNull();
    }

    @Test
    void shortPasswordIsRefusedWithTheConfiguredMinimum() throws Exception {
        mvc.perform(register("flow3@example.com", "1234567", true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The password must have at least 8 characters"));
        assertThat(repository.findByEmail("flow3@example.com")).isEmpty();
    }

    @Test
    void storedPasswordIsHashed() throws Exception {
        mvc.perform(register("flow4@example.com", "correct-horse", true)).andExpect(status().isCreated());

        assertThat(repository.findByEmail("flow4@example.com").orElseThrow().passwordHash())
                .startsWith("$2")
                .doesNotContain("correct-horse");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder register(
            String email, String password, boolean acceptedTerms) {
        return post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"name\":\"Emma\",\"email\":\"%s\",\"password\":\"%s\",\"acceptedTerms\":%s}"
                        .formatted(email, password, acceptedTerms));
    }
}
