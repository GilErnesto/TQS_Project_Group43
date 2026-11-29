package pt.ua.tqs.penedomove.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(PasswordSetupController.class)
@Import(SecurityConfig.class)
class PasswordSetupControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PasswordSetupService service;

    @Test
    void anonymousVisitorWithAValidLinkSeesWhoIsSettingThePassword() throws Exception {
        given(service.info("tok")).willReturn(new PasswordSetupInfo("Sofia", "sofia@example.com"));

        mvc.perform(get("/api/auth/password-setup/tok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Sofia"))
                .andExpect(jsonPath("$.email").value("sofia@example.com"));
    }

    @Test
    void unknownLinkIsNotFoundAndExpiredOrUsedLinkIsGone() throws Exception {
        given(service.info("nope")).willThrow(new PasswordSetupTokenNotFoundException());
        given(service.info("old")).willThrow(new PasswordSetupTokenExpiredException());

        mvc.perform(get("/api/auth/password-setup/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Unknown password setup link"));
        mvc.perform(get("/api/auth/password-setup/old"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").value("The password setup link has expired or was already used"));
    }

    @Test
    void settingThePasswordReturnsNoContent() throws Exception {
        mvc.perform(post("/api/auth/password-setup").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"tok\",\"password\":\"correct-horse\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(service).setPassword("tok", "correct-horse");
    }

    @Test
    void blankTokenOrPasswordIsABadRequest() throws Exception {
        for (var json : new String[] {"{\"token\":\"\",\"password\":\"x\"}", "{\"token\":\"tok\",\"password\":\" \"}", "{}"}) {
            mvc.perform(post("/api/auth/password-setup").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        verify(service, never()).setPassword(any(), any());
    }

    @Test
    void serviceErrorsBecomeClearMessages() throws Exception {
        willThrow(new WeakPasswordException(8)).given(service).setPassword("tok", "short");
        willThrow(new PasswordSetupTokenExpiredException()).given(service).setPassword("old", "correct-horse");

        mvc.perform(post("/api/auth/password-setup").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"tok\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The password must have at least 8 characters"));
        mvc.perform(post("/api/auth/password-setup").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"old\",\"password\":\"correct-horse\"}"))
                .andExpect(status().isGone());
    }
}
