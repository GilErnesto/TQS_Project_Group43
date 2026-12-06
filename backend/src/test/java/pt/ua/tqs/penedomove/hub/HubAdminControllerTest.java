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
        // Testa: que POST /api/admin/hubs devolve 201 com o hub criado e os seus campos.
        // Como: serviço mockado que aceita o NewHub "hub-02" do cliente c1; envia o JSON CREATE com sessão de admin.
        // Espera: 201 Created com code HUB-02, clientId c1, nome Centro, localização, capacidade 4 e 1 veículo.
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
        // Testa: que um pedido de criação de hub inválido é recusado antes de chegar ao serviço.
        // Como: repete para cada corpo JSON inválido da lista (código, cliente, nome, localização, capacidade); POST.
        // Espera: 400 Bad Request e o serviço create nunca é chamado.
        mvc.perform(post("/api/admin/hubs").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verify(service, never()).create(any(), any());
    }

    @Test
    void takenCodeIsAConflict() throws Exception {
        // Testa: que um código de hub já existente devolve 409 com mensagem JSON.
        // Como: serviço mockado a lançar HubCodeTakenException em qualquer create; envia o JSON CREATE.
        // Espera: 409 Conflict com message "A hub with this code already exists".
        given(service.create(any(), any())).willThrow(new HubCodeTakenException());

        mvc.perform(post("/api/admin/hubs").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CREATE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A hub with this code already exists"));
    }

    @Test
    void unknownClientIsABadRequest() throws Exception {
        // Testa: que um cliente inexistente na criação de hub devolve 400 com a mensagem do serviço.
        // Como: serviço mockado a lançar InvalidHubException("Unknown client"); envia o JSON CREATE.
        // Espera: 400 Bad Request com message "Unknown client".
        given(service.create(any(), any())).willThrow(new InvalidHubException("Unknown client"));

        mvc.perform(post("/api/admin/hubs").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CREATE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client"));
    }

    @Test
    void listsHubsOptionallyOfOneClientAndShowsOne() throws Exception {
        // Testa: que a listagem de hubs aceita filtro por cliente e que a consulta de um hub o devolve.
        // Como: serviço mockado com hubs("c1"), hubs(null) e hub("HUB-02"); GET com filtro, sem filtro e do código.
        // Espera: a lista tem HUB-02 com filtro, capacidade 4 sem filtro, e GET do hub devolve 200 com nome Centro.
        given(service.hubs("c1")).willReturn(List.of(HUB));
        given(service.hubs(null)).willReturn(List.of(HUB));
        given(service.hub("HUB-02")).willReturn(HUB);

        mvc.perform(get("/api/admin/hubs").param("clientId", "c1")).andExpect(jsonPath("$[0].code").value("HUB-02"));
        mvc.perform(get("/api/admin/hubs")).andExpect(jsonPath("$[0].capacity").value(4));
        mvc.perform(get("/api/admin/hubs/HUB-02")).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Centro"));
    }

    @Test
    void unknownHubIsNotFound() throws Exception {
        // Testa: que consultar um hub inexistente devolve 404 com mensagem JSON.
        // Como: serviço mockado a lançar HubNotFoundException para HUB-404; faz GET de /api/admin/hubs/HUB-404.
        // Espera: 404 Not Found com message "Hub not found".
        given(service.hub("HUB-404")).willThrow(new HubNotFoundException());

        mvc.perform(get("/api/admin/hubs/HUB-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Hub not found"));
    }

    @Test
    void updatingReturnsTheHub() throws Exception {
        // Testa: que PUT de um hub com dados válidos devolve o hub atualizado.
        // Como: serviço mockado que aceita os TERMS de HUB-02 para o administrador de teste; envia o JSON UPDATE com PUT.
        // Espera: 200 OK com code HUB-02.
        given(service.update("rui@penedomove.pt", "HUB-02", TERMS)).willReturn(HUB);

        mvc.perform(put("/api/admin/hubs/HUB-02").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("HUB-02"));
    }

    @Test
    void updatingIsValidated() throws Exception {
        // Testa: que uma atualização de hub com capacidade negativa é recusada pela validação do pedido.
        // Como: envia PUT de HUB-02 com um corpo de nome Centro, localização válida e capacidade -1.
        // Espera: 400 Bad Request.
        mvc.perform(put("/api/admin/hubs/HUB-02").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Centro\",\"location\":{\"lat\":40,\"lon\":-8},\"capacity\":-1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void capacityBelowTheVehiclesIsAConflict() throws Exception {
        // Testa: que reduzir a capacidade abaixo dos veículos do hub devolve 409 com mensagem JSON.
        // Como: serviço mockado a lançar CapacityBelowVehiclesException em qualquer update; envia PUT com o JSON UPDATE.
        // Espera: 409 Conflict com message "The capacity cannot be lower than the vehicles at the hub".
        given(service.update(any(), any(), any())).willThrow(new CapacityBelowVehiclesException());

        mvc.perform(put("/api/admin/hubs/HUB-02").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(UPDATE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The capacity cannot be lower than the vehicles at the hub"));
    }

    @Test
    void removingAnswersNoContent() throws Exception {
        // Testa: que DELETE de um hub remove-o e responde sem conteúdo.
        // Como: serviço mockado sem exceções; envia DELETE de /api/admin/hubs/HUB-02 com CSRF e verifica remove.
        // Espera: 204 No Content e remove é chamado com o administrador de teste e HUB-02.
        mvc.perform(delete("/api/admin/hubs/HUB-02").with(csrf())).andExpect(status().isNoContent());

        verify(service).remove("rui@penedomove.pt", "HUB-02");
    }

    @Test
    void hubInUseCannotBeRemoved() throws Exception {
        // Testa: que remover um hub com veículos ou reservas ativas devolve 409 com mensagem JSON.
        // Como: serviço simulado que lança HubInUseException em remove de HUB-02; envia DELETE com CSRF.
        // Espera: 409 Conflict com message "The hub still has vehicles or active bookings".
        willThrow(new HubInUseException()).given(service).remove("rui@penedomove.pt", "HUB-02");

        mvc.perform(delete("/api/admin/hubs/HUB-02").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The hub still has vehicles or active bookings"));
    }

    @Test
    void historyShowsEachChange() throws Exception {
        // Testa: que o histórico de alterações de um hub mostra ação, valores antes e depois, autor e data.
        // Como: serviço mockado com um HubChange UPDATED de HUB-02 (capacidade 4 para 8); GET com hubCode.
        // Espera: 200 OK com UPDATED, capacidade 4 antes e 8 depois, autor do administrador e changedAt em UTC.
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
        // Testa: que um utilizador com o papel CLIENT_MANAGER não pode gerir hubs na área de administração.
        // Como: sessão com papel CLIENT_MANAGER (anotação da classe substituída); faz GET de /api/admin/hubs.
        // Espera: 403 Forbidden.
        mvc.perform(get("/api/admin/hubs")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um pedido anónimo à área de administração de hubs é recusado com 401.
        // Como: utilizador anónimo (anotação @WithAnonymousUser); faz GET de /api/admin/hubs sem sessão.
        // Espera: 401 Unauthorized.
        mvc.perform(get("/api/admin/hubs")).andExpect(status().isUnauthorized());
    }
}
