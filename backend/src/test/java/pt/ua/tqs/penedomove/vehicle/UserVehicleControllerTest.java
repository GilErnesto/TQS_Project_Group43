package pt.ua.tqs.penedomove.vehicle;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(UserVehicleController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "emma@example.com", roles= "USER")
class UserVehicleControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserVehicleService service;

    @Test
    void listShowsTypeStateAndBattery() throws Exception {
        given(service.vehicles("emma@example.com", "A")).willReturn(List.of(
                new Vehicle("A-2", VehicleState.AVAILABLE, 75, null, "A", VehicleType.E_SCOOTER)));

        mvc.perform(get("/api/user/vehicles").param("clientId", "A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("A-2"))
                .andExpect(jsonPath("$[0].state").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].batteryPercent").value(75))
                .andExpect(jsonPath("$[0].type").value("E_SCOOTER"))
                .andExpect(jsonPath("$[0].clientId").doesNotExist());
    }

    @Test
    void missingClientIdIsABadRequest() throws Exception {
        mvc.perform(get("/api/user/vehicles")).andExpect(status().isBadRequest());
    }
}
