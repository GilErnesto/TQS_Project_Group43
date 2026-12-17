package pt.ua.tqs.penedomove.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SentEmailFlowIT {

    @Autowired
    private MockMvc mvc;

    private MockHttpSession login(String email, String password) throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void theAdminReadsTheSetPasswordLinkOfANewTechnicianAndTheLinkWorks() throws Exception {
        // Testa: que o admin lê no inbox simulado o link enviado ao técnico recém-criado e que o link é válido.
        // Como: cria o técnico pela API, lista os emails desse destinatário e abre o token do link.
        // Espera: um email com link /set-password?token=, e o token aceite pelo endpoint de definição de palavra-passe.
        var admin= login("admin", "admin");
        var email= "inbox-" + UUID.randomUUID() + "@staff.test";

        mvc.perform(post("/api/admin/accounts").with(csrf()).session(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Inbox Tech\",\"email\":\"" + email + "\",\"role\":\"TECHNICIAN\"}"))
                .andExpect(status().isCreated());

        var body= mvc.perform(get("/api/admin/sent-emails").session(admin).param("to", email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].to").value(email))
                .andReturn().getResponse().getContentAsString();

        var link= JsonPath.<String>read(body, "$[0].link");
        assertThat(link).contains("/set-password?token=");
        var token= link.substring(link.indexOf("token=") + "token=".length());

        mvc.perform(get("/api/auth/password-setup/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void theInboxNeedsASession() throws Exception {
        // Testa: que o inbox não é acessível sem sessão.
        // Como: faz GET sem sessão.
        // Espera: HTTP 401.
        mvc.perform(get("/api/admin/sent-emails")).andExpect(status().isUnauthorized());
    }
}
