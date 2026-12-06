package pt.ua.tqs.penedomove.maintenance;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(MaintenanceTicketController.class)
@Import(SecurityConfig.class)
class MaintenanceTicketControllerTest {

    private static final String SOFIA= "sofia@penedomove.pt";
    private static final MaintenanceTicket TICKET= new MaintenanceTicket(
            "t1", "EB-001", "HUB-01", "BRAKE", Severity.BLOCKING, TicketStatus.OPEN,
            Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-02T10:00:00Z"));
    private static final String BODY= """
            {"vehicleCode":"EB-001","faultCode":"BRAKE","severity":"BLOCKING"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MaintenanceTicketService service;

    private static MockHttpServletRequestBuilder openTicket(String body) {
        return post("/api/technician/tickets").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void openingATicketAnswers201WithTheTicket() throws Exception {
        // Testa: POST /api/technician/tickets cria o ticket e devolve-o.
        // Como: o técnico envia {vehicleCode, faultCode, severity}; o service devolve o ticket t1.
        // Espera: 201 e JSON com id, vehicleCode, hubCode, faultCode, severity, status, openedAt e slaDeadline; o service recebe o email do técnico.
        var request= new OpenTicketRequest("EB-001", "BRAKE", Severity.BLOCKING);
        given(service.open(SOFIA, request)).willReturn(TICKET);

        mvc.perform(openTicket(BODY).with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("t1"))
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.hubCode").value("HUB-01"))
                .andExpect(jsonPath("$.faultCode").value("BRAKE"))
                .andExpect(jsonPath("$.severity").value("BLOCKING"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.openedAt").value("2026-12-01T10:00:00Z"))
                .andExpect(jsonPath("$.slaDeadline").value("2026-12-02T10:00:00Z"));
        verify(service).open(SOFIA, request);
    }

    @Test
    void ticketCanBeReadById() throws Exception {
        // Testa: GET /api/technician/tickets/{id} devolve o ticket.
        // Como: o service conhece t1.
        // Espera: 200 com o id, o veículo e o prazo.
        given(service.find("t1")).willReturn(TICKET);

        mvc.perform(get("/api/technician/tickets/t1").with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("t1"))
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.slaDeadline").value("2026-12-02T10:00:00Z"));
    }

    @Test
    void unknownTicketIs404WithAMessage() throws Exception {
        // Testa: GET de um ticket que não existe.
        // Como: o service lança TicketNotFoundException.
        // Espera: 404 e {"message": "Ticket not found"}.
        given(service.find("nope")).willThrow(new TicketNotFoundException("Ticket not found"));

        mvc.perform(get("/api/technician/tickets/nope").with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ticket not found"));
    }

    @Test
    void invalidRequestIs400WithTheMessage() throws Exception {
        // Testa: um pedido inválido segundo o service.
        // Como: o service lança InvalidTicketException para um faultCode vazio.
        // Espera: 400 e a mensagem do service.
        given(service.open(any(), any())).willThrow(new InvalidTicketException("The type of fault is required."));

        mvc.perform(openTicket("{\"vehicleCode\":\"EB-001\",\"faultCode\":\"\",\"severity\":\"MINOR\"}")
                        .with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The type of fault is required."));
    }

    @ParameterizedTest
    @ValueSource(strings= {"{\"vehicleCode\":\"EB-001\",\"faultCode\":\"BRAKE\",\"severity\":\"HUGE\"}", "{not json", ""})
    void unreadableBodyIs400WithoutCallingTheService(String body) throws Exception {
        // Testa: corpo ilegível (severidade desconhecida, JSON inválido ou vazio).
        // Como: POST com esse corpo.
        // Espera: 400 com mensagem fixa, e o service não é chamado.
        mvc.perform(openTicket(body).with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request body is not valid."));
        verify(service, never()).open(any(), any());
    }

    @Test
    void unknownVehicleIs404() throws Exception {
        // Testa: abrir ticket para um veículo inexistente.
        // Como: o service lança TicketNotFoundException("Vehicle not found").
        // Espera: 404 com essa mensagem.
        given(service.open(any(), any())).willThrow(new TicketNotFoundException("Vehicle not found"));

        mvc.perform(openTicket(BODY).with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Vehicle not found"));
    }

    @Test
    void conflictIs409WithTheMessage() throws Exception {
        // Testa: segundo ticket aberto no mesmo veículo.
        // Como: o service lança TicketConflictException com o id do ticket aberto.
        // Espera: 409 e {"message": "The vehicle already has an open ticket: t1"}.
        given(service.open(any(), any())).willThrow(new TicketConflictException("The vehicle already has an open ticket: t1"));

        mvc.perform(openTicket(BODY).with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle already has an open ticket: t1"));
    }

    @Test
    void withoutLoginBothEndpointsAre401() throws Exception {
        // Testa: os endpoints de tickets exigem sessão.
        // Como: POST e GET sem utilizador.
        // Espera: 401 nos dois e o service não é chamado.
        mvc.perform(openTicket(BODY)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/technician/tickets/t1")).andExpect(status().isUnauthorized());
        verify(service, never()).open(any(), any());
        verify(service, never()).find(any());
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "ADMIN"})
    void otherRolesAre403(String role) throws Exception {
        // Testa: só o papel TECHNICIAN abre ou consulta tickets.
        // Como: POST e GET com um utilizador de outro papel.
        // Espera: 403 nos dois e o service não é chamado.
        mvc.perform(openTicket(BODY).with(user("x").roles(role))).andExpect(status().isForbidden());
        mvc.perform(get("/api/technician/tickets/t1").with(user("x").roles(role))).andExpect(status().isForbidden());
        verify(service, never()).open(any(), any());
        verify(service, never()).find(any());
    }
}
