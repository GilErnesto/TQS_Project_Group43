package pt.ua.tqs.penedomove.alert;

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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(FaultAlertController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "sofia@penedomove.pt", roles= "TECHNICIAN")
class FaultAlertControllerTest {

    private static final FaultAlert ALERT= new FaultAlert(
            "a1", "EB-001", "HUB-01", "MOTOR", Instant.parse("2026-11-28T10:00:00Z"), AlertStatus.OPEN, null);

    private static final String SOFIA= "sofia@penedomove.pt";
    private static final String BLOCKING= "{\"severity\":\"BLOCKING\"}";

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

    private static MockHttpServletRequestBuilder openTicket(String id, String body) {
        return post("/api/technician/alerts/%s/ticket".formatted(id)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void openingTicketReturnsTheTicketedAlert() throws Exception {
        // Testa: que POST /api/technician/alerts/{id}/ticket devolve o alerta já com ticket.
        // Como: o técnico envia {"severity":"MINOR"}; mock de openTicket("a1", MINOR, técnico) a devolver o alerta TICKETED com ticketId T-1.
        // Espera: 200 e JSON com status TICKETED e ticketId T-1; o service recebe a severidade e o email do técnico.
        given(service.openTicket("a1", Severity.MINOR, SOFIA)).willReturn(new FaultAlert(
                "a1", "EB-001", "HUB-01", "MOTOR", ALERT.readingAt(), AlertStatus.TICKETED, "T-1"));

        mvc.perform(openTicket("a1", "{\"severity\":\"MINOR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TICKETED"))
                .andExpect(jsonPath("$.ticketId").value("T-1"));
        verify(service).openTicket("a1", Severity.MINOR, SOFIA);
    }

    @Test
    void openingTicketWithoutAReadableSeverityIsABadRequest() throws Exception {
        // Testa: que o pedido sem corpo ou com uma severidade desconhecida é recusado.
        // Como: POST sem corpo e POST com {"severity":"HUGE"}.
        // Espera: 400 nos dois, sem chamar o service.
        mvc.perform(openTicket("a1", "")).andExpect(status().isBadRequest());
        mvc.perform(openTicket("a1", "{\"severity\":\"HUGE\"}")).andExpect(status().isBadRequest());
        verify(service, never()).openTicket(any(), any(), any());
    }

    @Test
    void unknownAlertIsNotFound() throws Exception {
        // Testa: que abrir ticket para um alerta inexistente responde 404.
        // Como: mock de openTicket("x", BLOCKING, técnico) a lançar AlertNotFoundException; pedido POST com CSRF.
        // Espera: 404 Not Found.
        given(service.openTicket("x", Severity.BLOCKING, SOFIA)).willThrow(new AlertNotFoundException("x"));

        mvc.perform(openTicket("x", BLOCKING)).andExpect(status().isNotFound());
    }

    @Test
    void alreadyTicketedAlertIsConflict() throws Exception {
        // Testa: que abrir ticket para um alerta que já tem ticket responde 409.
        // Como: mock de openTicket("a1", BLOCKING, técnico) a lançar AlertAlreadyTicketedException; pedido POST com CSRF.
        // Espera: 409 Conflict.
        given(service.openTicket("a1", Severity.BLOCKING, SOFIA)).willThrow(new AlertAlreadyTicketedException("a1"));

        mvc.perform(openTicket("a1", BLOCKING)).andExpect(status().isConflict());
    }

    @Test
    void missingTicketingIsNotImplemented() throws Exception {
        // Testa: que sem implementação de TicketOpener o endpoint responde 501.
        // Como: mock de openTicket("a1", BLOCKING, técnico) a lançar TicketingUnavailableException; pedido POST com CSRF.
        // Espera: 501 Not Implemented.
        given(service.openTicket("a1", Severity.BLOCKING, SOFIA)).willThrow(new TicketingUnavailableException());

        mvc.perform(openTicket("a1", BLOCKING)).andExpect(status().isNotImplemented());
    }
}
