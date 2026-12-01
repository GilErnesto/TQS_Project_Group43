package pt.ua.tqs.penedomove.vehicle;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(FleetController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles= "ADMIN")
class FleetControllerTest {

    private static final FleetVehicle VEHICLE= new FleetVehicle(
            "EB-001", VehicleType.E_BIKE, "Riese 3", VehicleState.UNAVAILABLE, 12, "HUB-01", "c1", "Penedo",
            Instant.parse("2026-12-01T09:00:00Z"), true);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FleetService service;

    @Test
    void listShowsStateBatteryHubClientLastReadingAndTheHighlight() throws Exception {
        given(service.fleet(FleetFilter.none())).willReturn(List.of(VEHICLE));

        mvc.perform(get("/api/admin/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("EB-001"))
                .andExpect(jsonPath("$[0].type").value("E_BIKE"))
                .andExpect(jsonPath("$[0].model").value("Riese 3"))
                .andExpect(jsonPath("$[0].state").value("UNAVAILABLE"))
                .andExpect(jsonPath("$[0].batteryPercent").value(12))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].clientId").value("c1"))
                .andExpect(jsonPath("$[0].clientName").value("Penedo"))
                .andExpect(jsonPath("$[0].lastReadingAt").value("2026-12-01T09:00:00Z"))
                .andExpect(jsonPath("$[0].telemetryOverdue").value(true));
    }

    @Test
    void everyFilterTakesOneOrMoreValues() throws Exception {
        var filter= new FleetFilter(
                Set.of(VehicleState.UNAVAILABLE, VehicleState.MAINTENANCE), Set.of("HUB-01"), Set.of("c1", "c2"),
                Set.of(VehicleType.E_SCOOTER));
        given(service.fleet(filter)).willReturn(List.of(VEHICLE));

        mvc.perform(get("/api/admin/vehicles")
                        .param("state", "UNAVAILABLE", "MAINTENANCE")
                        .param("hubCode", "HUB-01")
                        .param("clientId", "c1", "c2")
                        .param("type", "E_SCOOTER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("EB-001"));
    }

    @Test
    void unknownStateOrTypeIsABadRequest() throws Exception {
        mvc.perform(get("/api/admin/vehicles").param("state", "BROKEN")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/vehicles").param("type", "CAR")).andExpect(status().isBadRequest());

        verify(service, never()).fleet(any());
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void onlyAdminsSeeTheWholeFleet() throws Exception {
        mvc.perform(get("/api/admin/vehicles")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/vehicles")).andExpect(status().isUnauthorized());
    }
}
