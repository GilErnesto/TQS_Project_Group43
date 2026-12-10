package pt.ua.tqs.penedomove.route;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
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
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ScenicRouteController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= ScenicRouteControllerTest.EMAIL, roles= "USER")
class ScenicRouteControllerTest {

    static final String EMAIL= "emma@example.com";
    private static final String URL= "/api/user/routes/scenic";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ScenicRouteService service;

    @Test
    void aRouteShowsWhereItEndsWhatItTakesAndWhatThereIsToSee() throws Exception {
        // Testa: US5.1, a forma JSON de cada percurso, com o que o mapa precisa para o desenhar.
        // Como: GET com vehicleCode=EB-001; o serviço devolve um percurso até ao HUB-02 com um miradouro.
        // Espera: 200 com hub final, distância, subida, tempo, bateria, ponto de interesse e linha.
        given(service.suggest(EMAIL, "EB-001")).willReturn(List.of(new SuggestedRoute(
                "HUB-02", "Pedras Salgadas", 7071, 118, 36, 21,
                List.of(new PointOfInterest("Miradouro", PointKind.VIEWPOINT, 41.518, -7.6078)),
                List.of(new Location(41.5006, -7.6447), new Location(41.542, -7.603)))));

        mvc.perform(get(URL).param("vehicleCode", "EB-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].endHubCode").value("HUB-02"))
                .andExpect(jsonPath("$[0].endHubName").value("Pedras Salgadas"))
                .andExpect(jsonPath("$[0].distanceMetres").value(7071))
                .andExpect(jsonPath("$[0].climbMetres").value(118))
                .andExpect(jsonPath("$[0].estimatedMinutes").value(36))
                .andExpect(jsonPath("$[0].estimatedBatteryPercent").value(21))
                .andExpect(jsonPath("$[0].pointsOfInterest[0].name").value("Miradouro"))
                .andExpect(jsonPath("$[0].pointsOfInterest[0].kind").value("VIEWPOINT"))
                .andExpect(jsonPath("$[0].pointsOfInterest[0].lat").value(41.518))
                .andExpect(jsonPath("$[0].path.length()").value(2))
                .andExpect(jsonPath("$[0].path[0].lat").value(41.5006))
                .andExpect(jsonPath("$[0].path[0].lon").value(-7.6447));
    }

    @Test
    void noRouteWithinReachIsAnEmptyList() throws Exception {
        // Testa: sem percursos possíveis a resposta é uma lista vazia, e não um erro.
        // Como: o serviço devolve uma lista vazia.
        // Espera: 200 e [].
        given(service.suggest(EMAIL, "EB-001")).willReturn(List.of());

        mvc.perform(get(URL).param("vehicleCode", "EB-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void anUnknownVehicleIsNotFound() throws Exception {
        // Testa: um veículo desconhecido dá 404 com mensagem.
        // Como: o serviço recusa com notFound.
        // Espera: 404 e a mensagem da exceção.
        given(service.suggest(EMAIL, "EB-999")).willThrow(RouteException.notFound("Vehicle not found."));

        mvc.perform(get(URL).param("vehicleCode", "EB-999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Vehicle not found."));
    }

    @Test
    void aVehicleThatIsNotReadyIsAConflict() throws Exception {
        // Testa: um veículo fora de um hub ou em manutenção dá 409 com mensagem.
        // Como: o serviço recusa com conflict.
        // Espera: 409 e a mensagem da exceção.
        given(service.suggest(EMAIL, "EB-001"))
                .willThrow(RouteException.conflict("The vehicle is not at a hub ready to be used."));

        mvc.perform(get(URL).param("vehicleCode", "EB-001"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle is not at a hub ready to be used."));
    }

    @Test
    void theVehicleCodeIsRequired() throws Exception {
        // Testa: o pedido tem de dizer para que veículo são os percursos.
        // Como: GET sem vehicleCode.
        // Espera: 400 e o serviço não é chamado.
        mvc.perform(get(URL)).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void onlyUsersGetRoutes() throws Exception {
        // Testa: a área /api/user é só do papel USER.
        // Como: GET como técnico.
        // Espera: 403 e o serviço não é chamado.
        mvc.perform(get(URL).param("vehicleCode", "EB-001")).andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    @WithAnonymousUser
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: pedido sem sessão.
        // Como: GET anónimo.
        // Espera: 401 e o serviço não é chamado.
        mvc.perform(get(URL).param("vehicleCode", "EB-001")).andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }
}
