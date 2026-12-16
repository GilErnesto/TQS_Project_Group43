package pt.ua.tqs.penedomove.zone;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(UserZoneController.class)
@Import(SecurityConfig.class)
class UserZoneControllerTest {

    private static final String AREA= """
            {"type":"MultiPolygon","coordinates":[[[[-7.78,41.4],[-7.5,41.4],[-7.5,41.6],[-7.78,41.6],[-7.78,41.4]]]]}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ZoneAdministrationService service;

    private Zone zone() {
        return new Zone("z1", "c1", "Vila Pouca de Aguiar", JsonMapper.builder().build().readTree(AREA));
    }

    @Test
    void usersSeeTheZonesWithTheirAreaAsGeoJson() throws Exception {
        // Testa: US3.2, GET /api/user/zones devolve as zonas com a área em GeoJSON para o mapa.
        // Como: o service devolve a zona de Vila Pouca de Aguiar para o cliente c1.
        // Espera: 200 com id, cliente, nome e a área MultiPolygon com as coordenadas.
        given(service.zones("c1")).willReturn(List.of(zone()));

        mvc.perform(get("/api/user/zones").param("clientId", "c1").with(user("emma@x.pt").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("z1"))
                .andExpect(jsonPath("$[0].clientId").value("c1"))
                .andExpect(jsonPath("$[0].name").value("Vila Pouca de Aguiar"))
                .andExpect(jsonPath("$[0].area.type").value("MultiPolygon"))
                .andExpect(jsonPath("$[0].area.coordinates[0][0][1][0]").value(-7.5));
    }

    @Test
    void withoutAClientEveryActiveZoneIsListed() throws Exception {
        // Testa: o filtro clientId é opcional.
        // Como: GET sem clientId; o service recebe null.
        // Espera: 200 com a lista do service.
        given(service.zones(null)).willReturn(List.of(zone()));

        mvc.perform(get("/api/user/zones").with(user("emma@x.pt").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void onlyUsersUseThisEndpoint() throws Exception {
        // Testa: a área /api/user é só do papel USER.
        // Como: GET como admin e sem sessão.
        // Espera: 403 e 401, e o service não é chamado.
        mvc.perform(get("/api/user/zones").with(user("rui@x.pt").roles("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/user/zones")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
