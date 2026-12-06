package pt.ua.tqs.penedomove.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AccessControlIT {

    private static final Map<String, String> AREA_OF_ROLE= Map.of(
            "USER", "/api/user/area",
            "CLIENT_MANAGER", "/api/client/area",
            "TECHNICIAN", "/api/technician/area",
            "ADMIN", "/api/admin/area");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ServerProperties serverProperties;

    @Test
    void requestWithoutSessionIsUnauthorizedAndReturnsNoData() throws Exception {
        // Testa: que pedidos sem sessão às áreas protegidas recebem 401 sem corpo.
        // Como: faz GET sem sessão às áreas de cada papel e a /api/technician/alerts, via MockMvc.
        // Espera: todas as respostas são 401 com corpo vazio.
        for (var area : AREA_OF_ROLE.values()) {
            mvc.perform(get(area)).andExpect(status().isUnauthorized()).andExpect(content().string(""));
        }
        mvc.perform(get("/api/technician/alerts")).andExpect(status().isUnauthorized()).andExpect(content().string(""));
    }

    @Test
    void everyRoleReachesItsOwnAreaAndIsForbiddenFromTheOthers() throws Exception {
        // Testa: que cada papel chega à sua área e recebe 403 nas áreas dos outros papéis.
        // Como: para cada papel e cada área, faz GET com um utilizador simulado com esse papel, via MockMvc.
        // Espera: na área própria o resultado é 404 (sem controlador, mas passa a segurança); nas outras 403 vazio.
        for (var role : AREA_OF_ROLE.keySet()) {
            for (var entry : AREA_OF_ROLE.entrySet()) {
                var request= get(entry.getValue()).with(user("someone").roles(role));
                if (entry.getKey().equals(role)) {
                    mvc.perform(request).andExpect(status().isNotFound());
                } else {
                    mvc.perform(request).andExpect(status().isForbidden()).andExpect(content().string(""));
                }
            }
        }
    }

    @Test
    void technicianReachesTheAlertsAndOtherRolesDoNot() throws Exception {
        // Testa: que só o técnico acede a /api/technician/alerts.
        // Como: faz GET com um utilizador TECHNICIAN e depois com USER, CLIENT_MANAGER e ADMIN, via MockMvc.
        // Espera: o técnico recebe 200; os outros três papéis recebem 403 com corpo vazio.
        mvc.perform(get("/api/technician/alerts").with(user("t").roles("TECHNICIAN"))).andExpect(status().isOk());
        for (var role : new String[] {"USER", "CLIENT_MANAGER", "ADMIN"}) {
            mvc.perform(get("/api/technician/alerts").with(user("x").roles(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(""));
        }
    }

    @Test
    void registrationAndLoginAreOpenToAnonymousRequests() throws Exception {
        // Testa: que o registo e o login são públicos, ou seja, passam a segurança sem sessão.
        // Como: envia POST com corpo {} e token CSRF, sem sessão, a /api/accounts e a /api/auth/login.
        // Espera: ambos respondem 400 de validação, nunca 401 ou 403.
        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void clientListIsPublicSoVisitorsCanPickAClient() throws Exception {
        // Testa: que a lista pública de clientes está acessível sem sessão.
        // Como: faz GET anónimo a /api/clients, via MockMvc.
        // Espera: a resposta é 200.
        mvc.perform(get("/api/clients")).andExpect(status().isOk());
    }

    @Test
    void passwordSetupIsOpenToAnonymousVisitors() throws Exception {
        // Testa: que a definição de palavra-passe está aberta a visitantes anónimos.
        // Como: faz GET com um token desconhecido e POST com corpo {} a /api/auth/password-setup, sem sessão.
        // Espera: o GET responde 404 (token desconhecido) e o POST responde 400 (validação).
        mvc.perform(get("/api/auth/password-setup/unknown-token")).andExpect(status().isNotFound());
        mvc.perform(post("/api/auth/password-setup").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void healthEndpointStaysPublic() throws Exception {
        // Testa: que o endpoint de saúde do Actuator continua público.
        // Como: faz GET anónimo a /actuator/health, via MockMvc.
        // Espera: a resposta é 200.
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void stateChangingRequestWithoutCsrfTokenIsForbidden() throws Exception {
        // Testa: que um pedido que altera estado sem token CSRF é recusado.
        // Como: faz POST com corpo {} a /api/accounts sem o pedido csrf().
        // Espera: a resposta é 403.
        mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void sessionsExpireAfterThirtyDaysOfInactivity() {
        // Testa: que a sessão expira após 30 dias de inatividade.
        // Como: lê o timeout da sessão em ServerProperties, sem base de dados nem pedidos HTTP.
        // Espera: o timeout é exatamente Duration.ofDays(30).
        assertThat(serverProperties.getServlet().getSession().getTimeout()).isEqualTo(Duration.ofDays(30));
    }
}
