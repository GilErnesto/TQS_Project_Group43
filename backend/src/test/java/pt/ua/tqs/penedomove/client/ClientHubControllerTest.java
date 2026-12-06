package pt.ua.tqs.penedomove.client;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ClientHubController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "carlos@a.com", roles= "CLIENT_MANAGER")
class ClientHubControllerTest {

    private static final Hub HUB= new Hub("HUB-01", "A", "Centro", new Location(40.6405, -8.6538), 60, 25);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientBackofficeService service;

    @Test
    void hubListShowsCodeNameLocationCapacityAndVehicles() throws Exception {
        // Testa: a lista de hubs mostra código, nome, localização, capacidade e veículos, sem clientId.
        // Como: mocka service.hubs com HUB-01 (Centro, capacidade 60, 25 veículos) e faz GET a /api/client/hubs.
        // Espera: 200 com os valores do hub e o campo clientId ausente do JSON.
        given(service.hubs("carlos@a.com")).willReturn(List.of(HUB));

        mvc.perform(get("/api/client/hubs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("HUB-01"))
                .andExpect(jsonPath("$[0].name").value("Centro"))
                .andExpect(jsonPath("$[0].location.lat").value(40.6405))
                .andExpect(jsonPath("$[0].location.lon").value(-8.6538))
                .andExpect(jsonPath("$[0].capacity").value(60))
                .andExpect(jsonPath("$[0].vehicles").value(25))
                .andExpect(jsonPath("$[0].clientId").doesNotExist());
    }

    @Test
    void hubByCodeIsServedOrNotFound() throws Exception {
        // Testa: o detalhe de um hub da organização é devolvido, e um hub de outra organização dá 404.
        // Como: mocka service.hub para HUB-01 (devolve o hub) e HUB-02 (lança exceção) e faz GET aos dois caminhos.
        // Espera: 200 com code HUB-01 para HUB-01 e 404 para HUB-02.
        given(service.hub("carlos@a.com", "HUB-01")).willReturn(HUB);
        given(service.hub("carlos@a.com", "HUB-02")).willThrow(new ResourceNotFoundException());

        mvc.perform(get("/api/client/hubs/HUB-01")).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("HUB-01"));
        mvc.perform(get("/api/client/hubs/HUB-02")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles= "USER")
    void onlyClientManagersSeeHubs() throws Exception {
        // Testa: um utilizador com papel USER não consegue listar os hubs.
        // Como: a anotação @WithMockUser substitui o papel por USER e faz GET a /api/client/hubs.
        // Espera: 403.
        mvc.perform(get("/api/client/hubs")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: um pedido sem sessão à lista de hubs é recusado.
        // Como: a anotação @WithAnonymousUser simula um utilizador anónimo e faz GET a /api/client/hubs.
        // Espera: 401.
        mvc.perform(get("/api/client/hubs")).andExpect(status().isUnauthorized());
    }
}
