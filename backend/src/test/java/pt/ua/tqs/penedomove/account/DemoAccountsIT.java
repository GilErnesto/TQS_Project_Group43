package pt.ua.tqs.penedomove.account;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class DemoAccountsIT {

    private static final String DEMO_CLIENT= "11111111-1111-1111-1111-111111111111";

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @CsvSource({
            "utilizador@demo.penedomove.pt, USER,",
            "gestor@demo.penedomove.pt, CLIENT_MANAGER, " + DEMO_CLIENT,
            "tecnico@demo.penedomove.pt, TECHNICIAN,",
    })
    void demoAccountsLogInWithTheDemoPassword(String email, String role, String clientId) throws Exception {
        // Testa: as contas demo da migração entram com a palavra-passe demo que o ecrã de login preenche.
        // Como: login real com cada email demo e a palavra-passe penedomove-demo.
        // Espera: 200 com o papel certo, ativa; o gestor pertence à Demo Municipality.
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"penedomove-demo\"}".formatted(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value(role))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.clientId").value(clientId));
    }
}
