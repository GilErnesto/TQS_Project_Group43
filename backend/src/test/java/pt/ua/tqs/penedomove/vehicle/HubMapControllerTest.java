package pt.ua.tqs.penedomove.vehicle;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(HubMapController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= HubMapControllerTest.EMAIL, roles= "USER")
class HubMapControllerTest {

    static final String EMAIL= "emma@example.com";

    private static final HubOnMap HORTA= new HubOnMap("HUB-01", "client-1", "Horta", 38.53, -28.63,
            Map.of(VehicleType.E_BIKE, 2, VehicleType.E_SCOOTER, 1));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HubMapService service;

    @Test
    void eachHubShowsItsNameItsPositionAndItsAvailableVehiclesByType() throws Exception {
        // Testa: que cada hub do mapa traz código, nome, posição e disponíveis por tipo.
        // Como: mock do serviço com a Horta (2 bicicletas e 1 trotinete); GET /api/user/hubs/map.
        // Espera: HTTP 200 com code HUB-01, name Horta, lat 38.53, lon -28.63 e available E_BIKE 2 e E_SCOOTER 1.
        given(service.map(EMAIL, null)).willReturn(List.of(HORTA));

        mvc.perform(get("/api/user/hubs/map"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("HUB-01"))
                .andExpect(jsonPath("$[0].clientId").value("client-1"))
                .andExpect(jsonPath("$[0].name").value("Horta"))
                .andExpect(jsonPath("$[0].lat").value(38.53))
                .andExpect(jsonPath("$[0].lon").value(-28.63))
                .andExpect(jsonPath("$[0].available.E_BIKE").value(2))
                .andExpect(jsonPath("$[0].available.E_SCOOTER").value(1));
    }

    @Test
    void theClientIdReachesTheService() throws Exception {
        // Testa: que o parâmetro clientId chega ao serviço como filtro dos hubs.
        // Como: mock do serviço para client-1; GET com clientId client-1.
        // Espera: HTTP 200 com o hub devolvido pelo mock e o serviço chamado com client-1.
        given(service.map(EMAIL, "client-1")).willReturn(List.of(HORTA));

        mvc.perform(get("/api/user/hubs/map").param("clientId", "client-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("HUB-01"));

        verify(service).map(EMAIL, "client-1");
    }

    @Test
    void noHubsGivesAnEmptyList() throws Exception {
        // Testa: que sem hubs a resposta é uma lista vazia e não um erro.
        // Como: mock do serviço sem hubs; GET /api/user/hubs/map.
        // Espera: HTTP 200 com o corpo [].
        given(service.map(EMAIL, null)).willReturn(List.of());

        mvc.perform(get("/api/user/hubs/map"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que o mapa exige sessão iniciada.
        // Como: pedido sem utilizador autenticado.
        // Espera: HTTP 401.
        mvc.perform(get("/api/user/hubs/map")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void onlyUsersCanOpenTheMap() throws Exception {
        // Testa: que o mapa de hubs é só da área de utilizadores.
        // Como: pedido autenticado como técnico.
        // Espera: HTTP 403.
        mvc.perform(get("/api/user/hubs/map")).andExpect(status().isForbidden());
    }
}
