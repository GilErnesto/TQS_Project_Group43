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
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(FleetController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles= "ADMIN")
class FleetControllerTest {

    private static final FleetVehicle VEHICLE= new FleetVehicle(
            "EB-001", VehicleType.E_BIKE, "Riese 3", VehicleState.UNAVAILABLE, 12, "HUB-01", "c1", "Penedo",
            Instant.parse("2026-12-01T09:00:00Z"), true, new Location(41.5123, -7.6401));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FleetService service;

    @Test
    void listShowsStateBatteryHubClientLastReadingAndTheHighlight() throws Exception {
        // Testa: que a listagem da frota expõe todos os campos do veículo, incluindo o destaque de telemetria e a posição.
        // Como: mock do FleetService a devolver o veículo EB-001 com FleetFilter.none(), pedido GET sem filtros.
        // Espera: 200 OK e, no primeiro elemento, code EB-001, estado UNAVAILABLE, bateria 12 e telemetryOverdue true.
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
                .andExpect(jsonPath("$[0].telemetryOverdue").value(true))
                .andExpect(jsonPath("$[0].position.lat").value(41.5123))
                .andExpect(jsonPath("$[0].position.lon").value(-7.6401));
    }

    @Test
    void everyFilterTakesOneOrMoreValues() throws Exception {
        // Testa: que cada filtro aceita um ou mais valores repetidos e os entrega ao serviço num FleetFilter.
        // Como: mock do FleetService para o FleetFilter exato, pedido GET com state, hubCode, clientId e type repetidos.
        // Espera: 200 OK e o primeiro veículo devolvido com code EB-001.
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
        // Testa: que um estado ou tipo desconhecido é rejeitado antes de chegar ao serviço.
        // Como: dois pedidos GET com state BROKEN e com type CAR, seguidos de verificação de nenhuma chamada ao serviço.
        // Espera: 400 Bad Request nos dois pedidos e zero chamadas a FleetService.fleet.
        mvc.perform(get("/api/admin/vehicles").param("state", "BROKEN")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/vehicles").param("type", "CAR")).andExpect(status().isBadRequest());

        verify(service, never()).fleet(any());
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void onlyAdminsSeeTheWholeFleet() throws Exception {
        // Testa: que apenas o administrador vê a frota completa, e não um técnico autenticado.
        // Como: utilizador simulado com o papel TECHNICIAN faz GET /api/admin/vehicles.
        // Espera: 403 Forbidden.
        mvc.perform(get("/api/admin/vehicles")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um pedido sem sessão ao endpoint de administração é recusado.
        // Como: utilizador anónimo (@WithAnonymousUser) faz GET /api/admin/vehicles.
        // Espera: 401 Unauthorized.
        mvc.perform(get("/api/admin/vehicles")).andExpect(status().isUnauthorized());
    }
}
