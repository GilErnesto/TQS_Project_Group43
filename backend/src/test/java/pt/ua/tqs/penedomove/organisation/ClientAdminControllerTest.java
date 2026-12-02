package pt.ua.tqs.penedomove.organisation;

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

import java.math.BigDecimal;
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

@WebMvcTest(ClientAdminController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "rui@penedomove.pt", roles= "ADMIN")
class ClientAdminControllerTest {

    private static final String BODY= """
            {"name":"Junta de Cacia","type":"PARISH_COUNCIL","slaAvailabilityTargetPct":95,
             "slaTicketTargetPct":90.5,"commissionPct":12.25}""";
    private static final ClientTerms TERMS= new ClientTerms(
            "Junta de Cacia", ClientType.PARISH_COUNCIL, new BigDecimal("95"), new BigDecimal("90.5"), new BigDecimal("12.25"));
    private static final ClientDetails CLIENT= ClientDetails.of("c1", TERMS);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientAdministrationService service;

    @Test
    void registeringAClientAnswersCreatedWithItsTerms() throws Exception {
        given(service.register("rui@penedomove.pt", TERMS)).willReturn(CLIENT);

        mvc.perform(post("/api/admin/clients").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("c1"))
                .andExpect(jsonPath("$.name").value("Junta de Cacia"))
                .andExpect(jsonPath("$.type").value("PARISH_COUNCIL"))
                .andExpect(jsonPath("$.slaAvailabilityTargetPct").value(95.0))
                .andExpect(jsonPath("$.slaTicketTargetPct").value(90.5))
                .andExpect(jsonPath("$.commissionPct").value(12.25));
    }

    @ParameterizedTest
    @ValueSource(strings= {
        "{\"name\":\" \",\"type\":\"MUNICIPALITY\",\"slaAvailabilityTargetPct\":95,\"slaTicketTargetPct\":90,\"commissionPct\":10}",
        "{\"name\":\"A\",\"slaAvailabilityTargetPct\":95,\"slaTicketTargetPct\":90,\"commissionPct\":10}",
        "{\"name\":\"A\",\"type\":\"COMPANY\",\"slaAvailabilityTargetPct\":95,\"slaTicketTargetPct\":90,\"commissionPct\":10}",
        "{\"name\":\"A\",\"type\":\"MUNICIPALITY\",\"slaAvailabilityTargetPct\":100.5,\"slaTicketTargetPct\":90,\"commissionPct\":10}",
        "{\"name\":\"A\",\"type\":\"MUNICIPALITY\",\"slaAvailabilityTargetPct\":95,\"slaTicketTargetPct\":-1,\"commissionPct\":10}",
        "{\"name\":\"A\",\"type\":\"MUNICIPALITY\",\"slaAvailabilityTargetPct\":95,\"slaTicketTargetPct\":90}",
        "{\"name\":\"A\",\"type\":\"MUNICIPALITY\",\"slaAvailabilityTargetPct\":95,\"slaTicketTargetPct\":90,\"commissionPct\":10.125}"
    })
    void invalidClientIsRejected(String body) throws Exception {
        mvc.perform(post("/api/admin/clients").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verify(service, never()).register(any(), any());
    }

    @Test
    void takenNameIsAConflictWithAMessage() throws Exception {
        given(service.register("rui@penedomove.pt", TERMS)).willThrow(new ClientNameTakenException());

        mvc.perform(post("/api/admin/clients").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A client with this name already exists"));
    }

    @Test
    void registeringNeedsTheCsrfToken() throws Exception {
        mvc.perform(post("/api/admin/clients").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void listsAndShowsClients() throws Exception {
        given(service.clients()).willReturn(List.of(CLIENT));
        given(service.client("c1")).willReturn(CLIENT);

        mvc.perform(get("/api/admin/clients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("c1"))
                .andExpect(jsonPath("$[0].commissionPct").value(12.25));
        mvc.perform(get("/api/admin/clients/c1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Junta de Cacia"));
    }

    @Test
    void unknownClientIsNotFound() throws Exception {
        given(service.client("ghost")).willThrow(new ClientNotFoundException());

        mvc.perform(get("/api/admin/clients/ghost"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Client not found"));
    }

    @Test
    void updatingReturnsTheNewTerms() throws Exception {
        given(service.update("rui@penedomove.pt", "c1", TERMS)).willReturn(CLIENT);

        mvc.perform(put("/api/admin/clients/c1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaTicketTargetPct").value(90.5));
    }

    @Test
    void updatingIsValidatedLikeRegistering() throws Exception {
        mvc.perform(put("/api/admin/clients/c1").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"type\":\"MUNICIPALITY\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void removingAnswersNoContent() throws Exception {
        mvc.perform(delete("/api/admin/clients/c1").with(csrf())).andExpect(status().isNoContent());

        verify(service).remove("rui@penedomove.pt", "c1");
    }

    @Test
    void clientInUseCannotBeRemoved() throws Exception {
        willThrow(new ClientInUseException()).given(service).remove("rui@penedomove.pt", "c1");

        mvc.perform(delete("/api/admin/clients/c1").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The client still has hubs, vehicles or active bookings"));
    }

    @Test
    void historyShowsEachChangeWithItsTermsAuthorAndTime() throws Exception {
        given(service.changes("c1")).willReturn(List.of(new ClientChange(
                "c1", ClientChangeAction.REMOVED, TERMS, null, "rui@penedomove.pt", Instant.parse("2026-12-01T10:00:00Z"))));

        mvc.perform(get("/api/admin/client-changes").param("clientId", "c1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clientId").value("c1"))
                .andExpect(jsonPath("$[0].action").value("REMOVED"))
                .andExpect(jsonPath("$[0].before.commissionPct").value(12.25))
                .andExpect(jsonPath("$[0].after").doesNotExist())
                .andExpect(jsonPath("$[0].changedBy").value("rui@penedomove.pt"))
                .andExpect(jsonPath("$[0].changedAt").value("2026-12-01T10:00:00Z"));
    }

    @Test
    void historyOfEveryClientWhenNoneIsChosen() throws Exception {
        given(service.changes(null)).willReturn(List.of());

        mvc.perform(get("/api/admin/client-changes")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyAdminsManageClients() throws Exception {
        mvc.perform(get("/api/admin/clients")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/client-changes")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/clients")).andExpect(status().isUnauthorized());
    }
}
