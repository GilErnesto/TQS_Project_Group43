package pt.ua.tqs.penedomove.organisation;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ClientController.class)
@Import(SecurityConfig.class)
class ClientControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientRepository repository;

    @Test
    void anonymousVisitorsCanListTheClients() throws Exception {
        // Testa: que GET /api/clients é público e lista os clientes sem autenticação.
        // Como: mock de findAll() com o cliente penedo (MUNICIPALITY); pedido GET sem sessão.
        // Espera: 200 e JSON com id, name e type do cliente.
        given(repository.findAll()).willReturn(List.of(new Client("penedo", "Penedo Municipality", ClientType.MUNICIPALITY)));

        mvc.perform(get("/api/clients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("penedo"))
                .andExpect(jsonPath("$[0].name").value("Penedo Municipality"))
                .andExpect(jsonPath("$[0].type").value("MUNICIPALITY"));
    }
}
