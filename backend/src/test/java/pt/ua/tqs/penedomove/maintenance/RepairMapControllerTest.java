package pt.ua.tqs.penedomove.maintenance;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@WebMvcTest(RepairMapController.class)
@Import(SecurityConfig.class)
class RepairMapControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RepairMapService map;

    @Test
    void aTechnicianSeesTheVehiclesToRepairWithTheirTicket() throws Exception {
        // Testa: US3.3, GET /api/technician/vehicles/map.
        // Como: a técnica pede o mapa; o service devolve um veículo com ticket e outro só com alerta.
        // Espera: 200 com código, tipo, hub, posição, hora da leitura, avaria e o ticket (ou null).
        var ticket= new TicketView("t1", "EB-001", "HUB-01", "Penedo", "BRAKE", Severity.BLOCKING, TicketStatus.ASSIGNED,
                Instant.parse("2026-12-08T09:00:00Z"), Instant.parse("2026-12-09T09:00:00Z"), 300, Urgency.ON_TRACK,
                new AccountRef("ana-id", "Ana"));
        given(map.vehicles()).willReturn(List.of(
                new VehicleToRepair("EB-001", VehicleType.E_BIKE, "HUB-01", 40.64, -8.65,
                        Instant.parse("2026-12-08T10:00:00Z"), "BRAKE", ticket),
                new VehicleToRepair("ES-002", VehicleType.E_SCOOTER, null, 40.65, -8.66, null, "GPS", null)));

        mvc.perform(get("/api/technician/vehicles/map").with(user("sofia@penedomove.pt").roles("TECHNICIAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("EB-001"))
                .andExpect(jsonPath("$[0].type").value("E_BIKE"))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].lat").value(40.64))
                .andExpect(jsonPath("$[0].lon").value(-8.65))
                .andExpect(jsonPath("$[0].lastReadingAt").value("2026-12-08T10:00:00Z"))
                .andExpect(jsonPath("$[0].faultCode").value("BRAKE"))
                .andExpect(jsonPath("$[0].ticket.id").value("t1"))
                .andExpect(jsonPath("$[0].ticket.slaDeadline").value("2026-12-09T09:00:00Z"))
                .andExpect(jsonPath("$[0].ticket.assignee.name").value("Ana"))
                .andExpect(jsonPath("$[1].code").value("ES-002"))
                .andExpect(jsonPath("$[1].hubCode").isEmpty())
                .andExpect(jsonPath("$[1].faultCode").value("GPS"))
                .andExpect(jsonPath("$[1].ticket").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "ADMIN"})
    void otherRolesAreRefused(String role) throws Exception {
        // Testa: o mapa de manutenção é só da área do técnico.
        // Como: GET com um utilizador de cada outro papel.
        // Espera: 403 e o service não é chamado.
        mvc.perform(get("/api/technician/vehicles/map").with(user("someone@penedomove.pt").roles(role)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(map);
    }

    @Test
    void withoutASessionTheMapIsRefused() throws Exception {
        // Testa: pedido sem sessão.
        // Como: GET anónimo.
        // Espera: 401 e o service não é chamado.
        mvc.perform(get("/api/technician/vehicles/map")).andExpect(status().isUnauthorized());

        verifyNoInteractions(map);
    }
}
