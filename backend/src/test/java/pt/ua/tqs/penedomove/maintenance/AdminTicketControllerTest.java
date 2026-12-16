package pt.ua.tqs.penedomove.maintenance;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(AdminTicketController.class)
@Import(SecurityConfig.class)
class AdminTicketControllerTest {

    private static final String RUI= "rui@penedomove.pt";
    private static final AccountRef ANA= new AccountRef("ana-id", "Ana");
    private static final AccountRef BRUNO= new AccountRef("bruno-id", "Bruno");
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

    private static MockHttpServletRequestBuilder reassign(String id, String body) {
        return put("/api/admin/tickets/%s/assignee".formatted(id)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.with(user(RUI).roles("ADMIN"));
    }

    @Test
    void listShowsEveryFieldOfEachTicketInTheServiceOrder() throws Exception {
        // Testa: AC1 e AC2, o formato de GET /api/admin/tickets.
        // Como: sem filtro; o service devolve um ticket vencido atribuído à Ana e um ON_TRACK sem hub nem técnico.
        // Espera: 200, a mesma ordem, todos os campos; timeLeft em minutos (negativo no vencido); assignee e hubCode null no segundo.
        given(board.open(Set.of())).willReturn(List.of(LATE, FINE));

        mvc.perform(asAdmin(get("/api/admin/tickets")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("t1"))
                .andExpect(jsonPath("$[0].vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$[0].clientName").value("Penedo"))
                .andExpect(jsonPath("$[0].faultCode").value("BRAKE"))
                .andExpect(jsonPath("$[0].severity").value("BLOCKING"))
                .andExpect(jsonPath("$[0].status").value("ASSIGNED"))
                .andExpect(jsonPath("$[0].openedAt").value("2026-12-05T08:00:00Z"))
                .andExpect(jsonPath("$[0].slaDeadline").value("2026-12-06T08:00:00Z"))
                .andExpect(jsonPath("$[0].timeLeft").value(-125))
                .andExpect(jsonPath("$[0].urgency").value("OVERDUE"))
                .andExpect(jsonPath("$[0].assignee.id").value("ana-id"))
                .andExpect(jsonPath("$[0].assignee.name").value("Ana"))
                .andExpect(jsonPath("$[1].id").value("t2"))
                .andExpect(jsonPath("$[1].hubCode").isEmpty())
                .andExpect(jsonPath("$[1].urgency").value("ON_TRACK"))
                .andExpect(jsonPath("$[1].assignee").isEmpty());
    }

    @Test
    void urgencyFilterIsPassedToTheService() throws Exception {
        // Testa: o filtro opcional ?urgency=OVERDUE,DUE_SOON.
        // Como: GET com o filtro separado por vírgulas.
        // Espera: o service recebe {OVERDUE, DUE_SOON} e a resposta é a dele.
        given(board.open(Set.of(Urgency.OVERDUE, Urgency.DUE_SOON))).willReturn(List.of(LATE));

        mvc.perform(asAdmin(get("/api/admin/tickets").param("urgency", "OVERDUE,DUE_SOON")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("t1"));
    }

    @Test
    void unknownUrgencyIs400WithAFixedMessage() throws Exception {
        // Testa: um valor de urgência que não existe.
        // Como: GET ?urgency=LATE.
        // Espera: 400 com uma mensagem fixa que não repete o valor; o service não é chamado.
        mvc.perform(asAdmin(get("/api/admin/tickets").param("urgency", "LATE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request parameters are not valid."));
        verifyNoInteractions(board);
    }

    @Test
    void reassigningAnswersTheTicketAsTheListShowsIt() throws Exception {
        // Testa: AC3, PUT /api/admin/tickets/{id}/assignee.
        // Como: o admin Rui passa t1 ao Bruno; depois disso o service mostra t1 atribuído ao Bruno.
        // Espera: 200 com o ticket e o novo assignee; o service de atribuição recebe t1, o Bruno e o email do admin.
        var reassigned= new TicketView(LATE.id(), LATE.vehicleCode(), LATE.hubCode(), LATE.clientName(),
                LATE.faultCode(), LATE.severity(), TicketStatus.ASSIGNED, LATE.openedAt(), LATE.slaDeadline(),
                LATE.timeLeft(), LATE.urgency(), BRUNO);
        given(board.view("t1")).willReturn(reassigned);

        mvc.perform(asAdmin(reassign("t1", "{\"technicianId\":\"bruno-id\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("t1"))
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignee.id").value("bruno-id"))
                .andExpect(jsonPath("$.assignee.name").value("Bruno"));
        verify(assignments).assign("t1", "bruno-id", RUI);
    }

    @Test
    void invalidTechnicianIs400WithTheMessage() throws Exception {
        // Testa: técnico recusado pelo service.
        // Como: o service lança InvalidTicketException("The account is not a technician.").
        // Espera: 400 com essa mensagem.
        willThrow(new InvalidTicketException("The account is not a technician."))
                .given(assignments).assign("t1", "rui-id", RUI);

        mvc.perform(asAdmin(reassign("t1", "{\"technicianId\":\"rui-id\"}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The account is not a technician."));
    }

    @Test
    void unknownTicketIs404() throws Exception {
        // Testa: reatribuir um ticket inexistente.
        // Como: o service lança TicketNotFoundException.
        // Espera: 404 com a mensagem.
        willThrow(new TicketNotFoundException("Ticket not found")).given(assignments).assign("nope", "ana-id", RUI);

        mvc.perform(asAdmin(reassign("nope", "{\"technicianId\":\"ana-id\"}")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ticket not found"));
    }

    @Test
    void conflictIs409WithTheMessage() throws Exception {
        // Testa: reatribuir ao mesmo técnico (ou um ticket fechado).
        // Como: o service lança TicketConflictException.
        // Espera: 409 com a mensagem; não se lê o ticket depois.
        willThrow(new TicketConflictException("The ticket is already assigned to this technician."))
                .given(assignments).assign("t1", "ana-id", RUI);

        mvc.perform(asAdmin(reassign("t1", "{\"technicianId\":\"ana-id\"}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The ticket is already assigned to this technician."));
        verify(board, never()).view(any());
    }

    @ParameterizedTest
    @ValueSource(strings= {"{not json", ""})
    void unreadableBodyIs400WithoutCallingTheService(String body) throws Exception {
        // Testa: corpo ilegível no PUT.
        // Como: JSON inválido ou vazio.
        // Espera: 400 com a mensagem fixa; o service não é chamado.
        mvc.perform(asAdmin(reassign("t1", body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request body is not valid."));
        verifyNoInteractions(assignments);
    }

    @Test
    void historyListsWhoChangedTheTechnicianFromWhomToWhomAndWhen() throws Exception {
        // Testa: AC3 verificável, GET /api/admin/tickets/{id}/assignments.
        // Como: o service devolve duas mudanças: de ninguém para a Ana e da Ana para o Bruno, ambas pelo Rui.
        // Espera: 200 com from (null na primeira), to, changedBy e changedAt, pela ordem do service.
        var rui= new AccountRef("rui-id", "Rui");
        given(assignments.history("t1")).willReturn(List.of(
                new TicketAssignment(null, ANA, rui, Instant.parse("2026-12-06T09:00:00Z")),
                new TicketAssignment(ANA, BRUNO, rui, Instant.parse("2026-12-06T09:30:00.123456Z"))));

        mvc.perform(asAdmin(get("/api/admin/tickets/t1/assignments")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].from").isEmpty())
                .andExpect(jsonPath("$[0].to.name").value("Ana"))
                .andExpect(jsonPath("$[0].changedBy.id").value("rui-id"))
                .andExpect(jsonPath("$[0].changedBy.name").value("Rui"))
                .andExpect(jsonPath("$[0].changedAt").value("2026-12-06T09:00:00Z"))
                .andExpect(jsonPath("$[1].from.id").value("ana-id"))
                .andExpect(jsonPath("$[1].to.id").value("bruno-id"))
                .andExpect(jsonPath("$[1].changedAt").value("2026-12-06T09:30:00.123456Z"));
    }

    @Test
    void historyOfAnUnknownTicketIs404() throws Exception {
        // Testa: histórico de um ticket inexistente.
        // Como: o service lança TicketNotFoundException.
        // Espera: 404 com a mensagem.
        given(assignments.history("nope")).willThrow(new TicketNotFoundException("Ticket not found"));

        mvc.perform(asAdmin(get("/api/admin/tickets/nope/assignments")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ticket not found"));
    }

    @Test
    void techniciansAreListedWithIdAndName() throws Exception {
        // Testa: GET /api/admin/technicians, de que o ecrã de reatribuição precisa.
        // Como: o service devolve a Ana e o Bruno.
        // Espera: 200 com id e name de cada um.
        given(assignments.technicians()).willReturn(List.of(ANA, BRUNO));

        mvc.perform(asAdmin(get("/api/admin/technicians")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("ana-id"))
                .andExpect(jsonPath("$[0].name").value("Ana"))
                .andExpect(jsonPath("$[1].name").value("Bruno"));
    }

    @Test
    void withoutLoginEveryEndpointIs401() throws Exception {
        // Testa: os endpoints de admin exigem sessão.
        // Como: os quatro pedidos sem utilizador.
        // Espera: 401 em todos e nenhum service é chamado.
        mvc.perform(get("/api/admin/tickets")).andExpect(status().isUnauthorized());
        mvc.perform(reassign("t1", "{\"technicianId\":\"ana-id\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/tickets/t1/assignments")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/technicians")).andExpect(status().isUnauthorized());
        verifyNoInteractions(board, assignments);
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "TECHNICIAN"})
    void otherRolesAre403(String role) throws Exception {
        // Testa: só o ADMIN vê e reatribui tickets de todos os clientes.
        // Como: os quatro pedidos com um utilizador de outro papel.
        // Espera: 403 em todos e nenhum service é chamado.
        mvc.perform(get("/api/admin/tickets").with(user("x").roles(role))).andExpect(status().isForbidden());
        mvc.perform(reassign("t1", "{\"technicianId\":\"ana-id\"}").with(user("x").roles(role)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/tickets/t1/assignments").with(user("x").roles(role)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/technicians").with(user("x").roles(role))).andExpect(status().isForbidden());
        verifyNoInteractions(board, assignments);
    }
}
