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
        // Testa: que POST /state com um estado válido devolve 200 e o veículo atualizado.
        // Como: o VehicleOperationsService é mock e devolve o EB-001 para o estado MAINTENANCE pedido pelo admin.
        // Espera: HTTP 200 e o campo code igual a EB-001.
        given(service.changeState(ADMIN, "EB-001", VehicleState.MAINTENANCE)).willReturn(RETIRED);

        mvc.perform(post("/api/admin/vehicles/EB-001/state").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"MAINTENANCE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("EB-001"));
    }

    @Test
    void stateIsRequiredAndMustBeKnown() throws Exception {
        // Testa: que um pedido sem estado ou com estado desconhecido é rejeitado antes de chegar ao serviço.
        // Como: envia dois POST /state, um com corpo vazio e outro com o estado BROKEN, e verifica o serviço.
        // Espera: HTTP 400 nos dois casos e nenhuma chamada a changeState.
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
        // Testa: que uma transição recusada pelo serviço aparece como conflito com a razão na mensagem.
        // Como: o mock lança TransitionNotAllowedException de RETIRED para AVAILABLE e recebe POST /state com AVAILABLE.
        // Espera: HTTP 409 e o campo message com "A vehicle cannot go from RETIRED to AVAILABLE by hand".
        given(service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE)).willThrow(
                new TransitionNotAllowedException(VehicleState.RETIRED, VehicleState.AVAILABLE));

        mvc.perform(post("/api/admin/vehicles/EB-001/state").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"AVAILABLE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A vehicle cannot go from RETIRED to AVAILABLE by hand"));
    }

    @Test
    void vehicleUnderRepairIsAConflictWithTheReason() throws Exception {
        // Testa: que a recusa por ticket aberto chega ao cliente como 409 com a razão.
        // Como: o mock lança VehicleUnderRepairException ao pedir AVAILABLE para EB-001.
        // Espera: HTTP 409 e a mensagem do ticket aberto.
        given(service.changeState(ADMIN, "EB-001", VehicleState.AVAILABLE)).willThrow(new VehicleUnderRepairException());

        mvc.perform(post("/api/admin/vehicles/EB-001/state").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"state\":\"AVAILABLE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "The vehicle has an open maintenance ticket and stays in maintenance until the ticket is closed."));
    }

    @Test
    void retireRetiresTheVehicle() throws Exception {
        // Testa: que POST /retire devolve o veículo já reformado com o estado RETIRED.
        // Como: o mock de service.retire devolve o EB-001 em RETIRED e faz POST sem corpo, com CSRF.
        // Espera: HTTP 200 e o campo state com o valor RETIRED.
        given(service.retire(ADMIN, "EB-001")).willReturn(RETIRED);

        mvc.perform(post("/api/admin/vehicles/EB-001/retire").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("RETIRED"));
    }

    @Test
    void moveReturnsTheVehicleAtItsNewHub() throws Exception {
        // Testa: que POST /move com um hub válido devolve 200 com o veículo já no novo hub.
        // Como: o mock de service.move devolve o EB-001 e o pedido envia JSON com hubCode HUB-02 e CSRF.
        // Espera: HTTP 200.
        given(service.move(ADMIN, "EB-001", "HUB-02")).willReturn(RETIRED);

        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"HUB-02\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void moveNeedsAHub() throws Exception {
        // Testa: que um pedido de movimento com hubCode só com espaços é rejeitado pela validação.
        // Como: faz POST /move com hubCode " " e CSRF, com o serviço mock sem resposta configurada.
        // Espera: HTTP 400.
        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void vehicleThatCannotMoveIsAConflict() throws Exception {
        // Testa: que um veículo que não pode ser movido aparece como conflito com a mensagem do serviço.
        // Como: o mock lança VehicleNotMovableException com "The vehicle is in use" ao mover EB-001 para HUB-02.
        // Espera: HTTP 409 e o campo message com "The vehicle is in use".
        given(service.move(ADMIN, "EB-001", "HUB-02")).willThrow(new VehicleNotMovableException("The vehicle is in use"));

        mvc.perform(post("/api/admin/vehicles/EB-001/move").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubCode\":\"HUB-02\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle is in use"));
    }

    @Test
    void fullHubIsAConflictAndUnknownHubABadRequest() throws Exception {
        // Testa: que um hub cheio dá conflito e um hub desconhecido dá pedido inválido.
        // Como: o mock lança HubFullException para HUB-02 e InvalidVehicleException para HUB-99; faz dois POST /move.
        // Espera: HTTP 409 para HUB-02 e HTTP 400 para HUB-99.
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
        // Testa: que um veículo inexistente dá 404 nas operações administrativas.
        // Como: o mock de service.retire para NOPE-1 lança VehicleNotFoundException; faz POST /retire para esse código.
        // Espera: HTTP 404.
        given(service.retire(ADMIN, "NOPE-1")).willThrow(new VehicleNotFoundException());

        mvc.perform(post("/api/admin/vehicles/NOPE-1/retire").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void historyListsEveryChange() throws Exception {
        // Testa: que GET /history devolve cada alteração com origem, destino, hub, causa, autor e instante.
        // Como: o mock devolve uma entrada MANUAL de AVAILABLE para RETIRED feita pelo admin em 2026-12-01T10:00Z.
        // Espera: HTTP 200 e os campos from, to, hubCode, cause, changedBy e changedAt com esses valores.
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
        // Testa: que um técnico não consegue operar veículos e recebe 403.
        // Como: a anotação @WithMockUser põe um utilizador com o papel TECHNICIAN; faz POST /retire com CSRF.
        // Espera: HTTP 403.
        mvc.perform(post("/api/admin/vehicles/EB-001/retire").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um pedido anónimo ao histórico de um veículo é recusado com 401.
        // Como: a anotação @WithAnonymousUser simula um pedido sem sessão; faz GET /history de EB-001.
        // Espera: HTTP 401.
        mvc.perform(get("/api/admin/vehicles/EB-001/history")).andExpect(status().isUnauthorized());
    }
}
