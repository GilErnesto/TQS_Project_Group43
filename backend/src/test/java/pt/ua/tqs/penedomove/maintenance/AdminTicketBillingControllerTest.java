package pt.ua.tqs.penedomove.maintenance;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(AdminTicketBillingController.class)
@Import(SecurityConfig.class)
class AdminTicketBillingControllerTest {

    private static final String RUI= "rui@penedomove.pt";
    private static final ChargedTrip TRIP= new ChargedTrip("trip-1", new AccountRef("maria-id", "Maria"),
            Instant.parse("2026-11-30T09:00:00Z"), Instant.parse("2026-11-30T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TicketBillingService billing;

    private static MockHttpServletRequestBuilder mark(String body) {
        return put("/api/admin/tickets/t1/billing").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(user(RUI).roles("ADMIN"));
    }

    @Test
    void chargedRepairAnswersTheTripAndItsUser() throws Exception {
        // Testa: US10.5, PUT /api/admin/tickets/{id}/billing com CHARGED.
        // Como: o admin Rui marca t1 como cobrado; o service devolve a viagem da Maria.
        // Espera: 200 com o ticket, o veículo, billing CHARGED, e a viagem com id, utilizador e horas.
        given(billing.mark("t1", Billing.CHARGED)).willReturn(new TicketBilling("t1", "EB-001", Billing.CHARGED, TRIP));

        mvc.perform(asAdmin(mark("{\"billing\": \"CHARGED\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").value("t1"))
                .andExpect(jsonPath("$.vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.billing").value("CHARGED"))
                .andExpect(jsonPath("$.chargedTrip.id").value("trip-1"))
                .andExpect(jsonPath("$.chargedTrip.user.id").value("maria-id"))
                .andExpect(jsonPath("$.chargedTrip.user.name").value("Maria"))
                .andExpect(jsonPath("$.chargedTrip.startedAt").value("2026-11-30T09:00:00Z"))
                .andExpect(jsonPath("$.chargedTrip.endedAt").value("2026-11-30T10:00:00Z"));
    }

    @Test
    void freeRepairAnswersNoTrip() throws Exception {
        // Testa: PUT com FREE.
        // Como: o service devolve o ticket grátis, sem viagem.
        // Espera: 200, billing FREE e chargedTrip vazio.
        given(billing.mark("t1", Billing.FREE)).willReturn(new TicketBilling("t1", "EB-001", Billing.FREE, null));

        mvc.perform(asAdmin(mark("{\"billing\": \"FREE\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.billing").value("FREE"))
                .andExpect(jsonPath("$.chargedTrip").isEmpty());
    }

    @Test
    void refusedMarkingKeepsItsStatusAndMessage() throws Exception {
        // Testa: um pedido recusado pelo service, aqui um ticket que não está fechado.
        // Como: o service lança TicketConflictException.
        // Espera: 409 com {"message"}.
        given(billing.mark("t1", Billing.CHARGED))
                .willThrow(new TicketConflictException("Only a closed ticket can be marked free or charged."));

        mvc.perform(asAdmin(mark("{\"billing\": \"CHARGED\"}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Only a closed ticket can be marked free or charged."));
    }

    @ParameterizedTest
    @ValueSource(strings= {"{\"billing\": \"MAYBE\"}", "not json", ""})
    void malformedBodyIs400AndTheServiceIsNotCalled(String body) throws Exception {
        // Testa: valores que não são FREE nem CHARGED, JSON inválido e corpo vazio.
        // Como: PUT com cada um.
        // Espera: 400 e o service não é chamado.
        mvc.perform(asAdmin(mark(body))).andExpect(status().isBadRequest());
        verifyNoInteractions(billing);
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "TECHNICIAN"})
    void otherRolesAreForbidden(String role) throws Exception {
        // Testa: só o admin marca o reparo como grátis ou cobrado.
        // Como: PUT com os outros papéis.
        // Espera: 403 e o service não é chamado.
        mvc.perform(mark("{\"billing\": \"FREE\"}").with(user("x@penedomove.pt").roles(role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(billing);
    }

    @Test
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: pedido sem sessão.
        // Como: PUT anónimo.
        // Espera: 401 e o service não é chamado.
        mvc.perform(mark("{\"billing\": \"FREE\"}")).andExpect(status().isUnauthorized());
        verifyNoInteractions(billing);
    }

    @Test
    void closedTicketsAreListedWithTheirBilling() throws Exception {
        // Testa: GET /api/admin/closed-tickets.
        // Como: o service devolve um ticket fechado, cobrado da viagem da Maria.
        // Espera: 200 com o ticket, o cliente, o prazo cumprido, a causa do dano, billing CHARGED e a viagem.
        given(billing.closed()).willReturn(List.of(new ClosedTicketView("t1", "EB-001", "HUB-01", "Demo Municipality",
                "BRAKE", Severity.BLOCKING, Instant.parse("2026-11-30T11:00:00Z"), Instant.parse("2026-12-01T08:00:00Z"),
                true, "Pastilhas trocadas", "Queda", Billing.CHARGED, TRIP)));

        mvc.perform(asAdmin(get("/api/admin/closed-tickets")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("t1"))
                .andExpect(jsonPath("$[0].vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$[0].clientName").value("Demo Municipality"))
                .andExpect(jsonPath("$[0].closedAt").value("2026-12-01T08:00:00Z"))
                .andExpect(jsonPath("$[0].closedWithinSla").value(true))
                .andExpect(jsonPath("$[0].damageCause").value("Queda"))
                .andExpect(jsonPath("$[0].billing").value("CHARGED"))
                .andExpect(jsonPath("$[0].chargedTrip.user.name").value("Maria"));
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "TECHNICIAN"})
    void otherRolesCannotListClosedTickets(String role) throws Exception {
        // Testa: só o admin vê os tickets fechados de todos os clientes.
        // Como: GET com os outros papéis.
        // Espera: 403 e o service não é chamado.
        mvc.perform(get("/api/admin/closed-tickets").with(user("x@penedomove.pt").roles(role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(billing);
    }
}
