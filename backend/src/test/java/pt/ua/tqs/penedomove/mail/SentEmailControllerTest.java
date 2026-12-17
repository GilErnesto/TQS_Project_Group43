package pt.ua.tqs.penedomove.mail;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(SentEmailController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "boss@example.com", roles= "ADMIN")
class SentEmailControllerTest {

    private static final Email FIRST= new Email("sofia@staff.test", "Set your PenedoMove password",
            "Hello Sofia,\nSet your password: http://localhost:5173/set-password?token=abc_DEF-123\nThe link works once.");
    private static final Email SECOND= new Email("carlos@staff.test", "Welcome", "No link in this one.");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SimulatedEmailSender mailer;

    @Test
    void sentEmailsAreListedNewestFirstWithTheLinkTakenFromTheBody() throws Exception {
        // Testa: que o admin vê os emails simulados do mais recente para o mais antigo, com o link extraído.
        // Como: o envio simulado devolve dois emails por ordem de envio; faz GET sem filtro.
        // Espera: HTTP 200, o segundo email primeiro, o link do primeiro completo e o link do segundo nulo.
        given(mailer.sent()).willReturn(List.of(FIRST, SECOND));

        mvc.perform(get("/api/admin/sent-emails"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].to").value("carlos@staff.test"))
                .andExpect(jsonPath("$[0].link").doesNotExist())
                .andExpect(jsonPath("$[1].to").value("sofia@staff.test"))
                .andExpect(jsonPath("$[1].subject").value("Set your PenedoMove password"))
                .andExpect(jsonPath("$[1].link").value("http://localhost:5173/set-password?token=abc_DEF-123"));
    }

    @Test
    void theListCanBeLimitedToOneRecipient() throws Exception {
        // Testa: que o filtro to devolve só os emails desse destinatário.
        // Como: o envio simulado devolve o email da Sofia para o seu endereço; faz GET com to.
        // Espera: HTTP 200 com um só email, o da Sofia.
        given(mailer.sentTo("sofia@staff.test")).willReturn(List.of(FIRST));

        mvc.perform(get("/api/admin/sent-emails").param("to", "sofia@staff.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].to").value("sofia@staff.test"));
    }

    @Test
    void anEmptyInboxIsAnEmptyList() throws Exception {
        // Testa: que sem emails enviados a resposta é uma lista vazia e não um erro.
        // Como: o envio simulado não devolve nada; faz GET.
        // Espera: HTTP 200 com lista vazia.
        given(mailer.sent()).willReturn(List.of());

        mvc.perform(get("/api/admin/sent-emails"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @WithMockUser(username= "tech@example.com", roles= "TECHNICIAN")
    void onlyAdminsCanReadTheSentEmails() throws Exception {
        // Testa: que um técnico não lê os emails, porque trazem links de acesso a contas.
        // Como: autentica como técnico e faz GET.
        // Espera: HTTP 403.
        mvc.perform(get("/api/admin/sent-emails")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username= "user@example.com", roles= "USER")
    void aRegularUserCannotReadTheSentEmails() throws Exception {
        // Testa: que um utilizador normal não lê os emails.
        // Como: autentica como utilizador e faz GET.
        // Espera: HTTP 403.
        mvc.perform(get("/api/admin/sent-emails")).andExpect(status().isForbidden());
    }

    @Test
    void theListIsReadOnly() throws Exception {
        // Testa: que não existe forma de enviar emails por este endereço.
        // Como: faz POST com CSRF como admin.
        // Espera: HTTP 405.
        mvc.perform(post("/api/admin/sent-emails").with(csrf())).andExpect(status().isMethodNotAllowed());
    }
}
