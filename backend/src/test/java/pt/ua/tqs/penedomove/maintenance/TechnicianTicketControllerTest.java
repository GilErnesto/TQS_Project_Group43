package pt.ua.tqs.penedomove.maintenance;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(TechnicianTicketController.class)
@Import(SecurityConfig.class)
class TechnicianTicketControllerTest {

    private static final String SOFIA= "sofia@penedomove.pt";
    private static final AccountRef ANA= new AccountRef("ana-id", "Ana");
    private static final TicketView LATE= new TicketView("t1", "EB-001", "HUB-01", "Penedo", "BRAKE", Severity.BLOCKING,
            TicketStatus.ASSIGNED, Instant.parse("2026-12-05T08:00:00Z"), Instant.parse("2026-12-06T08:00:00Z"), -125,
            Urgency.OVERDUE, ANA);
    private static final TicketView FINE= new TicketView("t2", "ES-002", null, "Sintra", "LIGHT", Severity.MINOR,
            TicketStatus.OPEN, Instant.parse("2026-12-06T08:00:00Z"), Instant.parse("2026-12-09T08:00:00Z"), 4200,
            Urgency.ON_TRACK, null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TicketBoardService board;

    @MockitoBean
    private TicketAssignmentService assignments;

    @Test
    void listShowsEveryFieldOfEachTicketInTheServiceOrder() throws Exception {
        // Testa: AC1 e AC2, o formato de GET /api/technician/tickets.
        // Como: o service devolve um ticket vencido atribuído à Ana e um ON_TRACK sem hub nem técnico.
        // Espera: 200, a mesma ordem, vehicleCode, hubCode, faultCode, slaDeadline, timeLeft, urgency e assignee.
        given(board.open(Set.of())).willReturn(List.of(LATE, FINE));

        mvc.perform(get("/api/technician/tickets").with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("t1"))
                .andExpect(jsonPath("$[0].vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].faultCode").value("BRAKE"))
                .andExpect(jsonPath("$[0].slaDeadline").value("2026-12-06T08:00:00Z"))
                .andExpect(jsonPath("$[0].timeLeft").value(-125))
                .andExpect(jsonPath("$[0].urgency").value("OVERDUE"))
                .andExpect(jsonPath("$[0].assignee.name").value("Ana"))
                .andExpect(jsonPath("$[1].id").value("t2"))
                .andExpect(jsonPath("$[1].hubCode").isEmpty())
                .andExpect(jsonPath("$[1].urgency").value("ON_TRACK"))
                .andExpect(jsonPath("$[1].assignee").isEmpty());
    }

    @Test
    void takingATicketAnswersItAsTheListShowsIt() throws Exception {
        // Testa: AC3, POST /api/technician/tickets/{id}/assign-to-me.
        // Como: a técnica Sofia toma t2; depois disso o service mostra t2 atribuído à Ana.
        // Espera: 200 com o ticket e o assignee; o service recebe t2 e o email da Sofia.
        given(board.view("t2")).willReturn(LATE);

        mvc.perform(post("/api/technician/tickets/t2/assign-to-me").with(csrf()).with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("t1"))
                .andExpect(jsonPath("$.assignee.name").value("Ana"));
        verify(assignments).take("t2", SOFIA);
    }

    @Test
    void refusedTakingKeepsItsStatusAndMessage() throws Exception {
        // Testa: um ticket que já tem técnico.
        // Como: o service recusa com TicketConflictException.
        // Espera: 409 com {"message"}; o ticket não é lido de novo.
        willThrow(new TicketConflictException("The ticket is already assigned."))
                .given(assignments).take("t1", SOFIA);

        mvc.perform(post("/api/technician/tickets/t1/assign-to-me").with(csrf()).with(user(SOFIA).roles("TECHNICIAN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The ticket is already assigned."));
        verifyNoInteractions(board);
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "ADMIN"})
    void otherRolesAreForbiddenOnBothEndpoints(String role) throws Exception {
        // Testa: a área /api/technician/** só deixa entrar técnicos.
        // Como: GET e POST com os outros papéis.
        // Espera: 403 nos dois e nenhum service é chamado.
        mvc.perform(get("/api/technician/tickets").with(user("x@penedomove.pt").roles(role)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/technician/tickets/t1/assign-to-me").with(csrf()).with(user("x@penedomove.pt").roles(role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(board, assignments);
    }

    @Test
    void withoutASessionBothEndpointsAre401() throws Exception {
        // Testa: pedidos sem sessão.
        // Como: GET e POST anónimos.
        // Espera: 401 nos dois e nenhum service é chamado.
        mvc.perform(get("/api/technician/tickets")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/technician/tickets/t1/assign-to-me").with(csrf())).andExpect(status().isUnauthorized());
        verifyNoInteractions(board, assignments);
    }
}
