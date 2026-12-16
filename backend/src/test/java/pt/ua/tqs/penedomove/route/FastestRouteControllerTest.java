package pt.ua.tqs.penedomove.route;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(FastestRouteController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= FastestRouteControllerTest.EMAIL, roles= "USER")
class FastestRouteControllerTest {

    static final String EMAIL= "marta@example.com";
    private static final String URL= "/api/user/routes/fastest";
    private static final String TO_THE_HEALTH_CENTRE= URL + "?vehicleCode=EB-001&lat=41.5425&lon=-7.605";
    private static final Location HEALTH_CENTRE= new Location(41.5425, -7.605);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FastestRouteService service;

    @Test
    void theRoutesToTheDestinationComeInTheOrderOfTheService() throws Exception {
        // Testa: US5.2, o pedido leva o veículo e o destino, e a resposta mantém a ordem do serviço.
        // Como: GET para o centro de saúde; o serviço devolve um percurso de 18 minutos e outro de 25.
        // Espera: 200 com os dois por essa ordem, e o hub final, a distância e a linha do primeiro.
        var line= List.of(new Location(41.5006, -7.6447), new Location(41.542, -7.603));
        given(service.suggest(EMAIL, "EB-001", HEALTH_CENTRE)).willReturn(List.of(
                new SuggestedRoute("HUB-02", "Pedras Salgadas", 5786, 20, 18, 13, List.of(), line),
                new SuggestedRoute("HUB-02", "Pedras Salgadas", 7071, 118, 25, 21, List.of(), line)));

        mvc.perform(get(TO_THE_HEALTH_CENTRE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].endHubCode").value("HUB-02"))
                .andExpect(jsonPath("$[0].distanceMetres").value(5786))
                .andExpect(jsonPath("$[0].estimatedMinutes").value(18))
                .andExpect(jsonPath("$[0].path.length()").value(2))
                .andExpect(jsonPath("$[1].estimatedMinutes").value(25));
    }

    @Test
    void aDestinationOutOfRangeIsABadRequest() throws Exception {
        // Testa: um destino impossível dá 400 com mensagem.
        // Como: latitude 91; o serviço recusa com invalid.
        // Espera: 400 e a mensagem da exceção.
        given(service.suggest(EMAIL, "EB-001", new Location(91.0, 0.0)))
                .willThrow(RouteException.invalid("The destination is out of range."));

        mvc.perform(get(URL + "?vehicleCode=EB-001&lat=91&lon=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The destination is out of range."));
    }

    @ParameterizedTest
    @ValueSource(strings= {"?lat=41.5&lon=-7.6", "?vehicleCode=EB-001&lon=-7.6", "?vehicleCode=EB-001&lat=41.5",
        "?vehicleCode=EB-001&lat=north&lon=-7.6"})
    void theVehicleAndTheDestinationAreRequired(String query) throws Exception {
        // Testa: faltar o veículo ou uma coordenada, ou uma coordenada que não é um número.
        // Como: GET com cada pedido incompleto.
        // Espera: 400 e o serviço não é chamado.
        mvc.perform(get(URL + query)).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyUsersGetRoutes() throws Exception {
        // Testa: a área /api/user é só do papel USER.
        // Como: GET como gestor de cliente.
        // Espera: 403 e o serviço não é chamado.
        mvc.perform(get(TO_THE_HEALTH_CENTRE)).andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    @WithAnonymousUser
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: pedido sem sessão.
        // Como: GET anónimo.
        // Espera: 401 e o serviço não é chamado.
        mvc.perform(get(TO_THE_HEALTH_CENTRE)).andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }
}
