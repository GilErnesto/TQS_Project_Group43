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
        mvc.perform(get("/api/user/vehicles/search").param("lat", "40.64"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
        verify(service, never()).search(any(), any());
    }

    @Test
    void searchesOnBehalfOfTheLoggedInUser() throws Exception {
        mvc.perform(get("/api/user/vehicles/search")).andExpect(status().isOk());

        verify(service).search(EMAIL, VehicleSearch.of(null, null, null, null));
    }

    @Test
    void unknownVehicleTypeIsABadRequest() throws Exception {
        mvc.perform(get("/api/user/vehicles/search").param("type", "SKATEBOARD")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyUsersCanSearch() throws Exception {
        mvc.perform(get("/api/user/vehicles/search")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/user/vehicles/search")).andExpect(status().isUnauthorized());
    }
}
