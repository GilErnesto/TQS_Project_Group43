package pt.ua.tqs.penedomove.client;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.maintenance.ClientTicket;
import pt.ua.tqs.penedomove.maintenance.ClientTicketDetail;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.maintenance.TicketStatus;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ClientTicketController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "carlos@a.com", roles= "CLIENT_MANAGER")
class ClientTicketControllerTest {

    private static final Instant OPENED= Instant.parse("2026-12-05T08:00:00Z");
    private static final Instant DEADLINE= Instant.parse("2026-12-06T08:00:00Z");
    private static final Instant CLOSED_AT= Instant.parse("2026-12-06T07:00:00Z");
    private static final ClientTicket OPEN= new ClientTicket("t1", "EB-001", "HUB-01", "BRAKE", Severity.BLOCKING,
            TicketStatus.OPEN, OPENED, DEADLINE, null, null);
    private static final ClientTicket CLOSED= new ClientTicket("t2", "ES-002", null, "LIGHT", Severity.MINOR,
            TicketStatus.CLOSED, OPENED, DEADLINE, CLOSED_AT, true);
    private static final ClientTicketDetail DETAIL= new ClientTicketDetail("t2", "ES-002", null, "LIGHT", Severity.MINOR,
            TicketStatus.CLOSED, OPENED, DEADLINE, CLOSED_AT, true, "Replaced the lamp", "Worn out by use");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientBackofficeService service;

    @Test
    void listShowsStateDeadlineAndTheSlaResultOfEachTicket() throws Exception {
        // Testa: US10.6 AC2, o formato de GET /api/client/tickets.
        // Como: o service devolve um ticket aberto e um fechado dentro do prazo, sem hub no segundo.
        // Espera: 200, a mesma ordem, estado, prazo, closedAt e closedWithinSla (nulos no aberto); sem técnico, billing, viagem, notas nem causa.
        given(service.tickets("carlos@a.com", Set.of())).willReturn(List.of(OPEN, CLOSED));

        mvc.perform(get("/api/client/tickets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("t1"))
                .andExpect(jsonPath("$[0].vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].faultCode").value("BRAKE"))
                .andExpect(jsonPath("$[0].severity").value("BLOCKING"))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].openedAt").value("2026-12-05T08:00:00Z"))
                .andExpect(jsonPath("$[0].slaDeadline").value("2026-12-06T08:00:00Z"))
                .andExpect(jsonPath("$[0].closedAt").isEmpty())
                .andExpect(jsonPath("$[0].closedWithinSla").isEmpty())
                .andExpect(jsonPath("$[1].status").value("CLOSED"))
                .andExpect(jsonPath("$[1].hubCode").isEmpty())
                .andExpect(jsonPath("$[1].closedAt").value("2026-12-06T07:00:00Z"))
                .andExpect(jsonPath("$[1].closedWithinSla").value(true))
                .andExpect(jsonPath("$[0].assignee").doesNotExist())
                .andExpect(jsonPath("$[0].billing").doesNotExist())
                .andExpect(jsonPath("$[0].chargedTrip").doesNotExist())
                .andExpect(jsonPath("$[1].repairNotes").doesNotExist())
                .andExpect(jsonPath("$[1].damageCause").doesNotExist());
    }

    @Test
    void statusFilterIsPassedToTheService() throws Exception {
        // Testa: o filtro opcional ?status=OPEN,ASSIGNED.
        // Como: GET com o filtro separado por vírgulas.
        // Espera: o service recebe {OPEN, ASSIGNED} e a resposta é a dele.
        given(service.tickets("carlos@a.com", Set.of(TicketStatus.OPEN, TicketStatus.ASSIGNED))).willReturn(List.of(OPEN));

        mvc.perform(get("/api/client/tickets").param("status", "OPEN,ASSIGNED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("t1"));
    }

    @Test
    void unknownStatusIs400AndTheServiceIsNotCalled() throws Exception {
        // Testa: um estado que não existe.
        // Como: GET ?status=DONE.
        // Espera: 400 e o service não é chamado.
        mvc.perform(get("/api/client/tickets").param("status", "DONE")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void detailAddsWhatWasRepairedAndTheCause() throws Exception {
        // Testa: US10.6, GET /api/client/tickets/{id}.
        // Como: o service devolve o detalhe do ticket fechado t2.
        // Espera: 200 com os campos da lista mais repairNotes e damageCause; continua sem técnico, billing nem viagem.
        given(service.ticket("carlos@a.com", "t2")).willReturn(DETAIL);

        mvc.perform(get("/api/client/tickets/t2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("t2"))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedWithinSla").value(true))
                .andExpect(jsonPath("$.repairNotes").value("Replaced the lamp"))
                .andExpect(jsonPath("$.damageCause").value("Worn out by use"))
                .andExpect(jsonPath("$.assignee").doesNotExist())
                .andExpect(jsonPath("$.billing").doesNotExist())
                .andExpect(jsonPath("$.chargedTrip").doesNotExist());
    }

    @Test
    void ticketOfAnotherOrganisationIs404() throws Exception {
        // Testa: um ticket de outra organização, ou que não existe.
        // Como: o service lança ResourceNotFoundException.
        // Espera: 404.
        given(service.ticket("carlos@a.com", "t9")).willThrow(new ResourceNotFoundException());

        mvc.perform(get("/api/client/tickets/t9")).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "TECHNICIAN", "ADMIN"})
    void otherRolesAreForbidden(String role) throws Exception {
        // Testa: só o client manager vê os tickets da organização.
        // Como: GET à lista e ao detalhe com os outros papéis.
        // Espera: 403 nos dois e o service não é chamado.
        mvc.perform(get("/api/client/tickets").with(user("x@a.com").roles(role))).andExpect(status().isForbidden());
        mvc.perform(get("/api/client/tickets/t1").with(user("x@a.com").roles(role))).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithAnonymousUser
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: pedidos sem sessão.
        // Como: GET anónimo à lista e ao detalhe.
        // Espera: 401 nos dois e o service não é chamado.
        mvc.perform(get("/api/client/tickets")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/client/tickets/t1")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
