package pt.ua.tqs.penedomove.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class MetricsWithoutPasswordIT {

    @Autowired
    private MockMvc mvc;

    @Test
    void withoutAConfiguredPasswordEveryRequestIsRefused() throws Exception {
        // Testa: sem palavra-passe configurada o endpoint de métricas recusa tudo.
        // Como: GET com HTTP Basic, com uma palavra-passe vazia e com uma qualquer.
        // Espera: 401 nos dois casos, nunca um acesso aberto por esquecimento.
        mvc.perform(get("/actuator/prometheus").with(httpBasic("metrics", ""))).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").with(httpBasic("metrics", "anything"))).andExpect(status().isUnauthorized());
    }
}
