package pt.ua.tqs.penedomove.alert;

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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(FaultAlertController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles= "TECHNICIAN")
class FaultAlertControllerTest {

    private static final FaultAlert ALERT= new FaultAlert(
            "a1", "EB-001", "HUB-01", "MOTOR", Instant.parse("2026-11-28T10:00:00Z"), AlertStatus.OPEN, null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FaultAlertService service;

    @Test
    void listShowsVehicleHubFaultAndReadingTime() throws Exception {
        // Testa: que GET /api/technician/alerts lista os dados do alerta aberto.
        // Como: mock de openAlerts() com um alerta EB-001, HUB-01, falha MOTOR; pedido GET como TECHNICIAN.
        // Espera: 200 e JSON com id, vehicleId, hubId, faultCode, readingAt e status OPEN.
        given(service.openAlerts()).willReturn(List.of(ALERT));

        mvc.perform(get("/api/technician/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("a1"))
                .andExpect(jsonPath("$[0].vehicleId").value("EB-001"))
                .andExpect(jsonPath("$[0].hubId").value("HUB-01"))
                .andExpect(jsonPath("$[0].faultCode").value("MOTOR"))
                .andExpect(jsonPath("$[0].readingAt").value("2026-11-28T10:00:00Z"))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    void openingTicketReturnsTheTicketedAlert() throws Exception {
        // Testa: que POST /api/technician/alerts/{id}/ticket devolve o alerta já com ticket.
        // Como: mock de openTicket("a1") a devolver o alerta TICKETED com ticketId T-1; pedido POST com CSRF.
        // Espera: 200 e JSON com status TICKETED e ticketId T-1.
        given(service.openTicket("a1")).willReturn(new FaultAlert(
                "a1", "EB-001", "HUB-01", "MOTOR", ALERT.readingAt(), AlertStatus.TICKETED, "T-1"));

        mvc.perform(post("/api/technician/alerts/a1/ticket").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TICKETED"))
                .andExpect(jsonPath("$.ticketId").value("T-1"));
    }

    @Test
    void unknownAlertIsNotFound() throws Exception {
        // Testa: que abrir ticket para um alerta inexistente responde 404.
        // Como: mock de openTicket("x") a lançar AlertNotFoundException; pedido POST com CSRF.
        // Espera: 404 Not Found.
        given(service.openTicket("x")).willThrow(new AlertNotFoundException("x"));

        mvc.perform(post("/api/technician/alerts/x/ticket").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void alreadyTicketedAlertIsConflict() throws Exception {
        // Testa: que abrir ticket para um alerta que já tem ticket responde 409.
        // Como: mock de openTicket("a1") a lançar AlertAlreadyTicketedException; pedido POST com CSRF.
        // Espera: 409 Conflict.
        given(service.openTicket("a1")).willThrow(new AlertAlreadyTicketedException("a1"));

        mvc.perform(post("/api/technician/alerts/a1/ticket").with(csrf())).andExpect(status().isConflict());
    }

    @Test
    void missingTicketingIsNotImplemented() throws Exception {
        // Testa: que sem implementação de TicketOpener o endpoint responde 501.
        // Como: mock de openTicket("a1") a lançar TicketingUnavailableException; pedido POST com CSRF.
        // Espera: 501 Not Implemented.
        given(service.openTicket("a1")).willThrow(new TicketingUnavailableException());

        mvc.perform(post("/api/technician/alerts/a1/ticket").with(csrf())).andExpect(status().isNotImplemented());
    }
}
