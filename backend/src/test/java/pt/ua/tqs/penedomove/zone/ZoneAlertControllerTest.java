package pt.ua.tqs.penedomove.zone;

import static org.mockito.BDDMockito.given;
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
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ZoneAlertController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "rui@penedomove.pt", roles= "ADMIN")
class ZoneAlertControllerTest {

    private static final Instant READ_AT= Instant.parse("2026-12-01T10:00:00Z");
    private static final ZoneAlertView OPEN= new ZoneAlertView(
            "a1", "EB-001", "Emma", "emma@a.com", "Centro", new Position(40.5, -8.5), READ_AT, READ_AT.plusSeconds(1),
            ZoneAlertStatus.OPEN, null, null, null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ZoneAlertService service;

    @Test
    void openAlertsShowVehicleUserZoneLastPositionAndReadingTime() throws Exception {
        // Testa: que GET dos alertas abertos devolve os campos do alerta com os nomes JSON corretos.
        // Como: serviço simulado que devolve o alerta OPEN a1 para o estado OPEN; faz GET sem filtro.
        // Espera: 200 OK com id a1, veículo EB-001, Emma, zona Centro, posição 40.5/-8.5 e leitura às 10:00 UTC.
        given(service.alerts(ZoneAlertStatus.OPEN)).willReturn(List.of(OPEN));

        mvc.perform(get("/api/admin/zone-alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("a1"))
                .andExpect(jsonPath("$[0].vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$[0].userName").value("Emma"))
                .andExpect(jsonPath("$[0].userEmail").value("emma@a.com"))
                .andExpect(jsonPath("$[0].zoneName").value("Centro"))
                .andExpect(jsonPath("$[0].position.lat").value(40.5))
                .andExpect(jsonPath("$[0].position.lon").value(-8.5))
                .andExpect(jsonPath("$[0].readingAt").value("2026-12-01T10:00:00Z"))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    void closedAlertsCanBeListed() throws Exception {
        // Testa: que o filtro status=CLOSED é aceite e devolve uma lista vazia quando não há alertas.
        // Como: serviço simulado que devolve lista vazia para CLOSED; faz GET com status=CLOSED.
        // Espera: 200 OK com um array vazio.
        given(service.alerts(ZoneAlertStatus.CLOSED)).willReturn(List.of());

        mvc.perform(get("/api/admin/zone-alerts").param("status", "CLOSED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unknownStatusIsABadRequest() throws Exception {
        // Testa: que um estado desconhecido no filtro de alertas é recusado.
        // Como: faz GET de /api/admin/zone-alerts com status=SNOOZED.
        // Espera: 400 Bad Request.
        mvc.perform(get("/api/admin/zone-alerts").param("status", "SNOOZED")).andExpect(status().isBadRequest());
    }

    @Test
    void adminClosesAnAlert() throws Exception {
        // Testa: que o administrador fecha um alerta e recebe o alerta fechado com motivo ADMIN e autor.
        // Como: serviço simulado que devolve o alerta a1 fechado para o administrador de teste; faz POST com CSRF.
        // Espera: 200 OK com status CLOSED, closeReason ADMIN e closedBy do administrador de teste.
        var closed= new ZoneAlertView("a1", "EB-001", "Emma", "emma@a.com", "Centro", new Position(40.5, -8.5), READ_AT,
                READ_AT, ZoneAlertStatus.CLOSED, READ_AT.plusSeconds(60), CloseReason.ADMIN, "rui@penedomove.pt");
        given(service.close("a1", "rui@penedomove.pt")).willReturn(closed);

        mvc.perform(post("/api/admin/zone-alerts/a1/close").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closeReason").value("ADMIN"))
                .andExpect(jsonPath("$.closedBy").value("rui@penedomove.pt"));
    }

    @Test
    void closingAClosedAlertIsAConflictAndAnUnknownOneNotFound() throws Exception {
        // Testa: que fechar um alerta já fechado dá 409 e fechar um alerta inexistente dá 404, ambos com mensagem JSON.
        // Como: serviço simulado a lançar ZoneAlertClosedException para a1 e ZoneAlertNotFoundException para ghost.
        // Espera: a1 dá 409 com "The alert is already closed" e ghost dá 404 com "Alert not found".
        given(service.close("a1", "rui@penedomove.pt")).willThrow(new ZoneAlertClosedException());
        given(service.close("ghost", "rui@penedomove.pt")).willThrow(new ZoneAlertNotFoundException());

        mvc.perform(post("/api/admin/zone-alerts/a1/close").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The alert is already closed"));
        mvc.perform(post("/api/admin/zone-alerts/ghost/close").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Alert not found"));
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void onlyAdminsSeeZoneAlerts() throws Exception {
        // Testa: que um técnico não consegue ver os alertas de zona.
        // Como: sessão com o papel TECHNICIAN (anotação do método); faz GET de /api/admin/zone-alerts.
        // Espera: 403 Forbidden.
        mvc.perform(get("/api/admin/zone-alerts")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um pedido anónimo aos alertas de zona é recusado com 401.
        // Como: utilizador anónimo (anotação @WithAnonymousUser); faz GET de /api/admin/zone-alerts sem sessão.
        // Espera: 401 Unauthorized.
        mvc.perform(get("/api/admin/zone-alerts")).andExpect(status().isUnauthorized());
    }
}
