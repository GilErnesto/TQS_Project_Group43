package pt.ua.tqs.penedomove.vehicle;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(VehicleSearchController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= VehicleSearchControllerTest.EMAIL, roles= "USER")
class VehicleSearchControllerTest {

    static final String EMAIL= "emma@example.com";

    private static final HubAvailability CENTRO= new HubAvailability("HUB-01", "Centro", 1130L, List.of(
            new AvailableVehicle("EB-007", VehicleType.E_BIKE, 87)));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private VehicleSearchService service;

    @Test
    void eachHubShowsItsDistanceAndItsVehiclesWithTypeAndBattery() throws Exception {
        // Testa: que cada hub devolvido mostra a distância, o nome e os veículos com código, tipo e bateria.
        // Como: mock do serviço com o hub HUB-01 (Centro) e o EB-007; GET com lat 40.64 e lon -8.65.
        // Espera: HTTP 200; distanceMetres 1130, hubName Centro, EB-007 do tipo E_BIKE com bateria 87.
        given(service.search(EMAIL, VehicleSearch.of(null, null, 40.64, -8.65))).willReturn(List.of(CENTRO));

        mvc.perform(get("/api/user/vehicles/search").param("lat", "40.64").param("lon", "-8.65"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].hubName").value("Centro"))
                .andExpect(jsonPath("$[0].distanceMetres").value(1130))
                .andExpect(jsonPath("$[0].vehicles[0].code").value("EB-007"))
                .andExpect(jsonPath("$[0].vehicles[0].type").value("E_BIKE"))
                .andExpect(jsonPath("$[0].vehicles[0].batteryPercent").value(87));
    }

    @Test
    void filtersByHubAndType() throws Exception {
        // Testa: que os parâmetros hubCode e type chegam ao serviço como filtros da pesquisa.
        // Como: mock do serviço para HUB-01 e E_SCOOTER; GET com hubCode HUB-01 e type E_SCOOTER.
        // Espera: HTTP 200 com uma lista de um hub, HUB-01, que traz o veículo EB-007 devolvido pelo mock.
        given(service.search(EMAIL, VehicleSearch.of("HUB-01", VehicleType.E_SCOOTER, null, null)))
                .willReturn(List.of(CENTRO));

        mvc.perform(get("/api/user/vehicles/search").param("hubCode", "HUB-01").param("type", "E_SCOOTER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].vehicles[0].code").value("EB-007"));
    }

    @Test
    void latWithoutLonIsABadRequest() throws Exception {
        // Testa: que enviar só a latitude é um pedido inválido e nunca chega ao serviço.
        // Como: GET a /api/user/vehicles/search com apenas lat 40.64, sem mocks adicionais.
        // Espera: HTTP 400, corpo com o campo message, e nenhuma chamada a service.search.
        mvc.perform(get("/api/user/vehicles/search").param("lat", "40.64"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
        verify(service, never()).search(any(), any());
    }

    @Test
    void searchesOnBehalfOfTheLoggedInUser() throws Exception {
        // Testa: que a pesquisa é feita em nome do utilizador autenticado, identificado pelo e-mail.
        // Como: GET sem parâmetros com o utilizador EMAIL e papel USER, e verificação da chamada ao serviço.
        // Espera: HTTP 200 e service.search chamado com EMAIL e uma VehicleSearch sem filtros.
        mvc.perform(get("/api/user/vehicles/search")).andExpect(status().isOk());

        verify(service).search(EMAIL, VehicleSearch.of(null, null, null, null));
    }

    @Test
    void unknownVehicleTypeIsABadRequest() throws Exception {
        // Testa: que um tipo de veículo desconhecido é rejeitado logo com 400.
        // Como: GET a /api/user/vehicles/search com o parâmetro type igual a SKATEBOARD.
        // Espera: HTTP 400.
        mvc.perform(get("/api/user/vehicles/search").param("type", "SKATEBOARD")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyUsersCanSearch() throws Exception {
        // Testa: que só utilizadores com papel USER podem pesquisar, e um gestor de cliente é recusado.
        // Como: sobrepõe @WithMockUser com o papel CLIENT_MANAGER e faz GET a /api/user/vehicles/search.
        // Espera: HTTP 403.
        mvc.perform(get("/api/user/vehicles/search")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um pedido sem sessão é recusado com 401.
        // Como: sobrepõe @WithAnonymousUser e faz GET a /api/user/vehicles/search.
        // Espera: HTTP 401.
        mvc.perform(get("/api/user/vehicles/search")).andExpect(status().isUnauthorized());
    }
}
