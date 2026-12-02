package pt.ua.tqs.penedomove.vehicle;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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

@WebMvcTest(VehicleOperationsController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "rui@penedomove.pt", roles= "ADMIN")
class VehicleOperationsControllerTest {

    private static final String ADMIN= "rui@penedomove.pt";
    private static final RegisteredVehicle RETIRED= new RegisteredVehicle(
            "EB-001", VehicleType.E_BIKE, "Riese 3", "c1", "HUB-01", VehicleState.RETIRED, 40, null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private VehicleOperationsService service;

    @Test
    void stateChangeReturnsTheUpdatedVehicle() throws Exception {
        given(service.changeState(ADMIN, "EB-001", VehicleState.MAINTENANCE)).willReturn(RETIRED);

        mvc.perform(post("/api/admin/vehicles/EB-001/state").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"MAINTENANCE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("EB-001"));
    }

    @Test
    void stateIsRequiredAndMustBeKnown() throws Exception {
        mvc.perform(post("/api/admin/vehicles/EB-001/state").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/vehicles/EB-001/state").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"BROKEN\"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).changeState(any(), any(), any());
    }

    @Test
    void refusedTransitionIsAConflictWithTheReason() throws Exception {
        given(service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE)).willThrow(
                new TransitionNotAllowedException(VehicleState.RETIRED, VehicleState.AVAILABLE));

        mvc.perform(post("/api/admin/vehicles/EB-001/state").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"AVAILABLE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A vehicle cannot go from RETIRED to AVAILABLE by hand"));
    }

    @Test
    void retireRetiresTheVehicle() throws Exception {
        given(service.retire(ADMIN, "EB-001")).willReturn(RETIRED);

        mvc.perform(post("/api/admin/vehicles/EB-001/retire").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("RETIRED"));
    }

    @Test
    void moveReturnsTheVehicleAtItsNewHub() throws Exception {
        given(service.move(ADMIN, "EB-001", "HUB-02")).willReturn(RETIRED);

        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"HUB-02\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void moveNeedsAHub() throws Exception {
        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void vehicleThatCannotMoveIsAConflict() throws Exception {
        given(service.move(ADMIN, "EB-001", "HUB-02")).willThrow(new VehicleNotMovableException("The vehicle is in use"));

        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"HUB-02\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle is in use"));
    }

    @Test
    void fullHubIsAConflictAndUnknownHubABadRequest() throws Exception {
        given(service.move(ADMIN, "EB-001", "HUB-02")).willThrow(new HubFullException());
        given(service.move(ADMIN, "EB-001", "HUB-99")).willThrow(new InvalidVehicleException("Unknown hub"));

        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"HUB-02\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"HUB-99\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownVehicleIsNotFound() throws Exception {
        given(service.retire(ADMIN, "NOPE-1")).willThrow(new VehicleNotFoundException());

        mvc.perform(post("/api/admin/vehicles/NOPE-1/retire").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void historyListsEveryChange() throws Exception {
        given(service.history("EB-001")).willReturn(List.of(new VehicleHistoryEntry(
                VehicleState.AVAILABLE, VehicleState.RETIRED, "HUB-01", StateChangeCause.MANUAL, ADMIN,
                Instant.parse("2026-12-01T10:00:00Z"))));

        mvc.perform(get("/api/admin/vehicles/EB-001/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].from").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].to").value("RETIRED"))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].cause").value("MANUAL"))
                .andExpect(jsonPath("$[0].changedBy").value(ADMIN))
                .andExpect(jsonPath("$[0].changedAt").value("2026-12-01T10:00:00Z"));
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void onlyAdminsOperateVehicles() throws Exception {
        mvc.perform(post("/api/admin/vehicles/EB-001/retire").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/vehicles/EB-001/history")).andExpect(status().isUnauthorized());
    }
}
