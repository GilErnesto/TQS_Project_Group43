package pt.ua.tqs.penedomove.zone;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(ZoneController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles= "ADMIN")
class ZoneControllerTest {

    private static final String AREA_JSON= "{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[1,0],[1,1],[0,1],[0,0]]]}";
    private static final JsonNode AREA= JsonMapper.builder().build().readTree(AREA_JSON);
    private static final Zone ZONE= new Zone("z1", "c1", "Centro", AREA);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ZoneAdministrationService service;

    @Test
    void creatingAZoneAnswersCreatedWithItsGeoJson() throws Exception {
        // Testa: que POST de uma zona válida responde 201 com id, cliente, nome e área GeoJSON.
        // Como: serviço simulado que devolve ZONE para o cliente c1, nome Centro e área quadrada; faz POST com CSRF.
        // Espera: 201 Created com id z1, clientId c1, nome Centro e area.type Polygon.
        given(service.create(new NewZone("c1", "Centro", AREA))).willReturn(ZONE);

        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\"Centro\",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("z1"))
                .andExpect(jsonPath("$.clientId").value("c1"))
                .andExpect(jsonPath("$.name").value("Centro"))
                .andExpect(jsonPath("$.area.type").value("Polygon"));
    }

    @Test
    void zoneNeedsClientNameAndArea() throws Exception {
        // Testa: que uma zona sem cliente, com nome em branco ou sem área é recusada antes do serviço.
        // Como: faz três POST, cada um sem cliente, com nome só de espaço ou sem área; verifica o serviço.
        // Espera: os três pedidos dão 400 Bad Request e create nunca é chamado.
        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Centro\",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\" \",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\"Centro\"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).create(any());
    }

    @Test
    void invalidAreaOrClientIsABadRequestWithTheReason() throws Exception {
        // Testa: que um erro de validação do serviço chega ao cliente como 400 com a respetiva mensagem.
        // Como: serviço simulado a lançar InvalidZoneException("Unknown client"); faz POST de uma zona válida do c1.
        // Espera: 400 Bad Request com message "Unknown client".
        given(service.create(any())).willThrow(new InvalidZoneException("Unknown client"));

        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\"Centro\",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client"));
    }

    @Test
    void listsTheZonesOfAClient() throws Exception {
        // Testa: que a listagem de zonas é filtrada pelo cliente pedido.
        // Como: serviço simulado que devolve a zona z1 para o cliente c1; faz GET com clientId=c1.
        // Espera: 200 OK com o id z1 no primeiro elemento da lista.
        given(service.zones("c1")).willReturn(List.of(ZONE));

        mvc.perform(get("/api/admin/zones").param("clientId", "c1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("z1"));
    }

    @Test
    void removingAnswersNoContentOrNotFound() throws Exception {
        // Testa: que remover uma zona existente responde 204 e remover uma zona inexistente responde 404.
        // Como: serviço simulado que lança ZoneNotFoundException para "ghost"; faz DELETE de z1 e de ghost com CSRF.
        // Espera: z1 dá 204, ghost dá 404 com message "Zone not found" e remove é chamado com z1.
        willThrow(new ZoneNotFoundException()).given(service).remove("ghost");

        mvc.perform(delete("/api/admin/zones/z1").with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/zones/ghost").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Zone not found"));
        verify(service).remove("z1");
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyAdminsManageZones() throws Exception {
        // Testa: que um CLIENT_MANAGER não consegue gerir zonas na área de administração.
        // Como: sessão com o papel CLIENT_MANAGER (anotação do método); faz GET de /api/admin/zones com clientId c1.
        // Espera: 403 Forbidden.
        mvc.perform(get("/api/admin/zones").param("clientId", "c1")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um pedido anónimo à administração de zonas é recusado com 401.
        // Como: utilizador anónimo (anotação @WithAnonymousUser); faz GET de /api/admin/zones com clientId c1 sem sessão.
        // Espera: 401 Unauthorized.
        mvc.perform(get("/api/admin/zones").param("clientId", "c1")).andExpect(status().isUnauthorized());
    }
}
