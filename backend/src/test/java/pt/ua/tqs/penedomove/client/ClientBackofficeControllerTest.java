package pt.ua.tqs.penedomove.client;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.resident.ResidentRequestAlreadyDecidedException;
import pt.ua.tqs.penedomove.resident.ResidentRequestNotFoundException;
import pt.ua.tqs.penedomove.resident.ResidentStatus;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import pt.ua.tqs.penedomove.vehicle.FleetRow;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@WebMvcTest({ClientVehicleController.class, ClientUserController.class, ClientResidentController.class})
@Import(SecurityConfig.class)
@WithMockUser(username= "carlos@a.com", roles= "CLIENT_MANAGER")
class ClientBackofficeControllerTest {

    private static final FleetRow ROW= new FleetRow("A-1", VehicleType.E_BIKE, "Riese 3", VehicleState.AVAILABLE, 80,
            "HUB-A", "A", "Org A", Instant.parse("2026-11-28T10:00:00Z"));
    private static final RegisteredVehicle VEHICLE= new RegisteredVehicle("A-1", VehicleType.E_BIKE, "Riese 3", "A",
            "HUB-A", VehicleState.AVAILABLE, 80, Instant.parse("2026-11-28T10:00:00Z"));
    private static final Account USER= new Account("u1", "Emma", "emma@a.com", "$2a$secret", Role.USER, "A", AccountStatus.ACTIVE);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientBackofficeService service;

    @Test
    void vehicleListShowsStateBatteryAndLastReading() throws Exception {
        given(service.vehicles("carlos@a.com")).willReturn(List.of(ROW));

        mvc.perform(get("/api/client/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("A-1"))
                .andExpect(jsonPath("$[0].state").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].batteryPercent").value(80))
                .andExpect(jsonPath("$[0].lastReadingAt").value("2026-11-28T10:00:00Z"))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-A"))
                .andExpect(jsonPath("$[0].type").value("E_BIKE"));
    }

    @Test
    void vehicleByIdIsServedForTheLoggedInManager() throws Exception {
        given(service.vehicle("carlos@a.com", "A-1")).willReturn(VEHICLE);

        mvc.perform(get("/api/client/vehicles/A-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("A-1"))
                .andExpect(jsonPath("$.hubCode").value("HUB-A"));
    }

    @Test
    void notFoundVehicleIsA404() throws Exception {
        given(service.vehicle("carlos@a.com", "B-1")).willThrow(new ResourceNotFoundException());

        mvc.perform(get("/api/client/vehicles/B-1")).andExpect(status().isNotFound());
    }

    @Test
    void userListShowsNameEmailAndRoleWithoutSecrets() throws Exception {
        given(service.users("carlos@a.com")).willReturn(List.of(USER));

        mvc.perform(get("/api/client/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("u1"))
                .andExpect(jsonPath("$[0].name").value("Emma"))
                .andExpect(jsonPath("$[0].email").value("emma@a.com"))
                .andExpect(jsonPath("$[0].role").value("USER"))
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist())
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void userByIdAndNotFoundUser() throws Exception {
        given(service.user("carlos@a.com", "u1")).willReturn(USER);
        given(service.user("carlos@a.com", "u2")).willThrow(new ResourceNotFoundException());

        mvc.perform(get("/api/client/users/u1")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value("u1"));
        mvc.perform(get("/api/client/users/u2")).andExpect(status().isNotFound());
    }

    @Test
    void managerWithoutOrganisationGets403() throws Exception {
        given(service.vehicles("carlos@a.com")).willThrow(new AccessDeniedException("no organisation"));

        mvc.perform(get("/api/client/vehicles")).andExpect(status().isForbidden()).andExpect(content().string(""));
    }

    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");

    @Test
    void residentRequestsShowWhoAskedAndTheStatus() throws Exception {
        given(service.residentRequests("carlos@a.com")).willReturn(List.of(
                new ResidentRequestView("r1", "u1", "Emma", "emma@a.com", ResidentStatus.PENDING, T)));

        mvc.perform(get("/api/client/resident-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("r1"))
                .andExpect(jsonPath("$[0].name").value("Emma"))
                .andExpect(jsonPath("$[0].email").value("emma@a.com"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void approveAndRejectReturnTheDecidedRequest() throws Exception {
        given(service.approveResident("carlos@a.com", "r1")).willReturn(
                new ResidentRequestView("r1", "u1", "Emma", "emma@a.com", ResidentStatus.APPROVED, T));
        given(service.rejectResident("carlos@a.com", "r2")).willReturn(
                new ResidentRequestView("r2", "u2", "Rui", "rui@a.com", ResidentStatus.REJECTED, T));

        mvc.perform(post("/api/client/resident-requests/r1/approve").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mvc.perform(post("/api/client/resident-requests/r2/reject").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void unknownOrOtherOrganisationsRequestIsA404AndDecidedOneIsA409() throws Exception {
        given(service.approveResident("carlos@a.com", "zzz")).willThrow(new ResidentRequestNotFoundException());
        given(service.rejectResident("carlos@a.com", "r9")).willThrow(new ResidentRequestAlreadyDecidedException());

        mvc.perform(post("/api/client/resident-requests/zzz/approve").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/client/resident-requests/r9/reject").with(csrf())).andExpect(status().isConflict());
    }
}
