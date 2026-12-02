package pt.ua.tqs.penedomove.hub;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(HubAdminController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "rui@penedomove.pt", roles= "ADMIN")
class HubAdminControllerTest {

    private static final String CREATE= """
            {"code":"hub-02","clientId":"c1","name":"Centro","location":{"lat":40.6405,"lon":-8.6538},"capacity":4}""";
    private static final String UPDATE= """
            {"name":"Centro","location":{"lat":40.6405,"lon":-8.6538},"capacity":4}""";
    private static final Location CENTRE= new Location(40.6405, -8.6538);
    private static final HubTerms TERMS= new HubTerms("Centro", CENTRE, 4);
    private static final Hub HUB= new Hub("HUB-02", "c1", "Centro", CENTRE, 4, 1);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HubAdministrationService service;

    @Test
    void creatingAnswersCreatedWithTheHub() throws Exception {
        given(service.create("rui@penedomove.pt", new NewHub("hub-02", "c1", "Centro", CENTRE, 4))).willReturn(HUB);

        mvc.perform(post("/api/admin/hubs").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CREATE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("HUB-02"))
                .andExpect(jsonPath("$.clientId").value("c1"))
                .andExpect(jsonPath("$.name").value("Centro"))
                .andExpect(jsonPath("$.location.lat").value(40.6405))
                .andExpect(jsonPath("$.location.lon").value(-8.6538))
                .andExpect(jsonPath("$.capacity").value(4))
                .andExpect(jsonPath("$.vehicles").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings= {
        "{\"code\":\"H\",\"clientId\":\"c1\",\"name\":\"N\",\"location\":{\"lat\":40,\"lon\":-8},\"capacity\":4}",
        "{\"code\":\"HUB/2\",\"clientId\":\"c1\",\"name\":\"N\",\"location\":{\"lat\":40,\"lon\":-8},\"capacity\":4}",
        "{\"code\":\"HUB-2\",\"name\":\"N\",\"location\":{\"lat\":40,\"lon\":-8},\"capacity\":4}",
        "{\"code\":\"HUB-2\",\"clientId\":\"c1\",\"name\":\" \",\"location\":{\"lat\":40,\"lon\":-8},\"capacity\":4}",
        "{\"code\":\"HUB-2\",\"clientId\":\"c1\",\"name\":\"N\",\"capacity\":4}",
        "{\"code\":\"HUB-2\",\"clientId\":\"c1\",\"name\":\"N\",\"location\":{\"lat\":91,\"lon\":-8},\"capacity\":4}",
        "{\"code\":\"HUB-2\",\"clientId\":\"c1\",\"name\":\"N\",\"location\":{\"lat\":40,\"lon\":-181},\"capacity\":4}",
        "{\"code\":\"HUB-2\",\"clientId\":\"c1\",\"name\":\"N\",\"location\":{\"lon\":-8},\"capacity\":4}",
        "{\"code\":\"HUB-2\",\"clientId\":\"c1\",\"name\":\"N\",\"location\":{\"lat\":40,\"lon\":-8},\"capacity\":0}",
        "{\"code\":\"HUB-2\",\"clientId\":\"c1\",\"name\":\"N\",\"location\":{\"lat\":40,\"lon\":-8}}"
    })
    void invalidHubIsRejected(String body) throws Exception {
        mvc.perform(post("/api/admin/hubs").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verify(service, never()).create(any(), any());
    }

    @Test
    void takenCodeIsAConflict() throws Exception {
        given(service.create(any(), any())).willThrow(new HubCodeTakenException());

        mvc.perform(post("/api/admin/hubs").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CREATE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A hub with this code already exists"));
    }

    @Test
    void unknownClientIsABadRequest() throws Exception {
        given(service.create(any(), any())).willThrow(new InvalidHubException("Unknown client"));

        mvc.perform(post("/api/admin/hubs").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CREATE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client"));
    }

    @Test
    void listsHubsOptionallyOfOneClientAndShowsOne() throws Exception {
        given(service.hubs("c1")).willReturn(List.of(HUB));
        given(service.hubs(null)).willReturn(List.of(HUB));
        given(service.hub("HUB-02")).willReturn(HUB);

        mvc.perform(get("/api/admin/hubs").param("clientId", "c1")).andExpect(jsonPath("$[0].code").value("HUB-02"));
        mvc.perform(get("/api/admin/hubs")).andExpect(jsonPath("$[0].capacity").value(4));
        mvc.perform(get("/api/admin/hubs/HUB-02")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Centro"));
    }

    @Test
    void unknownHubIsNotFound() throws Exception {
        given(service.hub("HUB-404")).willThrow(new HubNotFoundException());

        mvc.perform(get("/api/admin/hubs/HUB-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Hub not found"));
    }

    @Test
    void updatingReturnsTheHub() throws Exception {
        given(service.update("rui@penedomove.pt", "HUB-02", TERMS)).willReturn(HUB);

        mvc.perform(put("/api/admin/hubs/HUB-02").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("HUB-02"));
    }

    @Test
    void updatingIsValidated() throws Exception {
        mvc.perform(put("/api/admin/hubs/HUB-02").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Centro\",\"location\":{\"lat\":40,\"lon\":-8},\"capacity\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void capacityBelowTheVehiclesIsAConflict() throws Exception {
        given(service.update(any(), any(), any())).willThrow(new CapacityBelowVehiclesException());

        mvc.perform(put("/api/admin/hubs/HUB-02").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The capacity cannot be lower than the vehicles at the hub"));
    }

    @Test
    void removingAnswersNoContent() throws Exception {
        mvc.perform(delete("/api/admin/hubs/HUB-02").with(csrf())).andExpect(status().isNoContent());

        verify(service).remove("rui@penedomove.pt", "HUB-02");
    }

    @Test
    void hubInUseCannotBeRemoved() throws Exception {
        willThrow(new HubInUseException()).given(service).remove("rui@penedomove.pt", "HUB-02");

        mvc.perform(delete("/api/admin/hubs/HUB-02").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The hub still has vehicles or active bookings"));
    }

    @Test
    void historyShowsEachChange() throws Exception {
        given(service.changes("HUB-02")).willReturn(List.of(new HubChange(
                "HUB-02", HubChangeAction.UPDATED, TERMS, new HubTerms("Centro", CENTRE, 8), "rui@penedomove.pt",
                Instant.parse("2026-12-01T10:00:00Z"))));

        mvc.perform(get("/api/admin/hub-changes").param("hubCode", "HUB-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hubCode").value("HUB-02"))
                .andExpect(jsonPath("$[0].action").value("UPDATED"))
                .andExpect(jsonPath("$[0].before.capacity").value(4))
                .andExpect(jsonPath("$[0].after.capacity").value(8))
                .andExpect(jsonPath("$[0].changedBy").value("rui@penedomove.pt"))
                .andExpect(jsonPath("$[0].changedAt").value("2026-12-01T10:00:00Z"));
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyAdminsManageHubs() throws Exception {
        mvc.perform(get("/api/admin/hubs")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/hubs")).andExpect(status().isUnauthorized());
    }
}
