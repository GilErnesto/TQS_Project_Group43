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

@WebMvcTest(VehicleSuggestionController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= VehicleSuggestionControllerTest.EMAIL, roles= "USER")
class VehicleSuggestionControllerTest {

    static final String EMAIL= "emma@example.com";
    private static final String URL= "/api/user/vehicles/suggestions";

    private static final HubAvailability MIRADOURO= new HubAvailability("HUB-02", "Miradouro", 2400L, List.of(
            new AvailableVehicle("ES-004", VehicleType.E_SCOOTER, 71)));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HubSuggestionService service;

    @Test
    void suggestedHubsHaveTheSameShapeAsTheSearchResults() throws Exception {
        given(service.suggestions(EMAIL, VehicleSearch.of("HUB-01", VehicleType.E_SCOOTER, null, null)))
                .willReturn(List.of(MIRADOURO));

        mvc.perform(get(URL).param("hubCode", "HUB-01").param("type", "E_SCOOTER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-02"))
                .andExpect(jsonPath("$[0].hubName").value("Miradouro"))
                .andExpect(jsonPath("$[0].distanceMetres").value(2400))
                .andExpect(jsonPath("$[0].vehicles[0].code").value("ES-004"))
                .andExpect(jsonPath("$[0].vehicles[0].type").value("E_SCOOTER"))
                .andExpect(jsonPath("$[0].vehicles[0].batteryPercent").value(71));
    }

    @Test
    void passesTheUserLocationOnBehalfOfTheLoggedInUser() throws Exception {
        mvc.perform(get(URL).param("hubCode", "HUB-01").param("lat", "40.64").param("lon", "-8.65"))
                .andExpect(status().isOk());

        verify(service).suggestions(EMAIL, VehicleSearch.of("HUB-01", null, 40.64, -8.65));
    }

    @Test
    void noSuggestionsIsAnEmptyList() throws Exception {
        mvc.perform(get(URL).param("hubCode", "HUB-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void latWithoutLonIsABadRequest() throws Exception {
        mvc.perform(get(URL).param("hubCode", "HUB-01").param("lat", "40.64"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Both lat and lon are needed to sort hubs by distance"));
        verify(service, never()).suggestions(any(), any());
    }

    @Test
    void withoutALocationOrAHubIsABadRequest() throws Exception {
        given(service.suggestions(EMAIL, VehicleSearch.of(null, null, null, null)))
                .willThrow(new InvalidSearchException("A location or a hub is needed to find the nearest hubs"));

        mvc.perform(get(URL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A location or a hub is needed to find the nearest hubs"));
    }

    @Test
    void anUnknownHubIsNotFound() throws Exception {
        given(service.suggestions(EMAIL, VehicleSearch.of("HUB-99", null, null, null)))
                .willThrow(new UnknownHubException());

        mvc.perform(get(URL).param("hubCode", "HUB-99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Hub not found"));
    }

    @Test
    void unknownVehicleTypeIsABadRequest() throws Exception {
        mvc.perform(get(URL).param("hubCode", "HUB-01").param("type", "SKATEBOARD"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyUsersGetSuggestions() throws Exception {
        mvc.perform(get(URL).param("hubCode", "HUB-01")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get(URL).param("hubCode", "HUB-01")).andExpect(status().isUnauthorized());
    }
}
