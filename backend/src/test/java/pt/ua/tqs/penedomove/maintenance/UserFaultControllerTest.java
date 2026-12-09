package pt.ua.tqs.penedomove.maintenance;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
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

@WebMvcTest(UserFaultController.class)
@Import(SecurityConfig.class)
class UserFaultControllerTest {

    private static final String RIDER= "rita@penedomove.pt";
    private static final MaintenanceTicket TICKET= new MaintenanceTicket(
            "t1", "EB-001", "HUB-01", "BRAKE", Severity.BLOCKING, TicketStatus.OPEN,
            Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-02T10:00:00Z"));
    private static final String BODY= """
            {"tripId":"trip-1","faultCode":"BRAKE","severity":"BLOCKING"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserFaultService service;

    private static MockHttpServletRequestBuilder report(String body) {
        return post("/api/user/faults").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void reportingAFaultAnswers201WithTheTicket() throws Exception {
        // Testa: POST /api/user/faults abre o ticket do veículo da viagem do utilizador.
        // Como: a Rita envia {tripId, faultCode, severity}; o service devolve o ticket t1.
        // Espera: 201 com o ticket (id, veículo, hub, avaria, gravidade, estado, prazo); o service recebe o email da Rita e o pedido.
        var request= new FaultReportRequest("trip-1", "BRAKE", Severity.BLOCKING);
        given(service.report(RIDER, request)).willReturn(TICKET);

        mvc.perform(report(BODY).with(user(RIDER).roles("USER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("t1"))
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.faultCode").value("BRAKE"))
                .andExpect(jsonPath("$.severity").value("BLOCKING"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.slaDeadline").value("2026-12-02T10:00:00Z"));
        verify(service).report(RIDER, request);
    }

    @Test
    void aTripThatIsNotTheUsersIs404() throws Exception {
        // Testa: reportar com a viagem de outra pessoa, ou uma que não terminou.
        // Como: o service lança TicketNotFoundException("Trip not found").
        // Espera: 404 e {"message": "Trip not found"}.
        given(service.report(any(), any())).willThrow(new TicketNotFoundException("Trip not found"));

        mvc.perform(report(BODY).with(user(RIDER).roles("USER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Trip not found"));
    }

    @Test
    void aVehicleThatAlreadyHasATicketIs409() throws Exception {
        // Testa: reportar um veículo que já tem ticket aberto.
        // Como: o service lança TicketConflictException com o id do ticket.
        // Espera: 409 e a mensagem do service.
        given(service.report(any(), any())).willThrow(new TicketConflictException("The vehicle already has an open ticket: t1"));

        mvc.perform(report(BODY).with(user(RIDER).roles("USER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle already has an open ticket: t1"));
    }

    @Test
    void invalidRequestIs400WithTheMessage() throws Exception {
        // Testa: um pedido inválido segundo o service.
        // Como: o service lança InvalidTicketException para uma avaria vazia.
        // Espera: 400 e a mensagem do service.
        given(service.report(any(), any())).willThrow(new InvalidTicketException("The type of fault is required."));

        mvc.perform(report("{\"tripId\":\"trip-1\",\"faultCode\":\"\",\"severity\":\"MINOR\"}")
                        .with(user(RIDER).roles("USER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The type of fault is required."));
    }

    @ParameterizedTest
    @ValueSource(strings= {"{\"tripId\":\"trip-1\",\"faultCode\":\"BRAKE\",\"severity\":\"HUGE\"}", "{not json", ""})
    void unreadableBodyIs400WithoutCallingTheService(String body) throws Exception {
        // Testa: corpo ilegível (gravidade desconhecida, JSON inválido ou vazio).
        // Como: POST com esse corpo.
        // Espera: 400 com mensagem fixa, e o service não é chamado.
        mvc.perform(report(body).with(user(RIDER).roles("USER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request body is not valid."));
        verify(service, never()).report(any(), any());
    }

    @Test
    void withoutLoginItIs401() throws Exception {
        // Testa: reportar exige sessão.
        // Como: POST sem utilizador.
        // Espera: 401 e o service não é chamado.
        mvc.perform(report(BODY)).andExpect(status().isUnauthorized());
        verify(service, never()).report(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings= {"TECHNICIAN", "CLIENT_MANAGER", "ADMIN"})
    void otherRolesAre403(String role) throws Exception {
        // Testa: só o utilizador final reporta por aqui (o técnico abre tickets na sua área).
        // Como: POST com um utilizador de outro papel.
        // Espera: 403 e o service não é chamado.
        mvc.perform(report(BODY).with(user("x").roles(role))).andExpect(status().isForbidden());
        verify(service, never()).report(any(), any());
    }
}
