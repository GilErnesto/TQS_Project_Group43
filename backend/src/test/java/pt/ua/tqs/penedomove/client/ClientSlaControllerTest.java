package pt.ua.tqs.penedomove.client;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.kpi.DayAvailability;
import pt.ua.tqs.penedomove.kpi.HubSla;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;
import pt.ua.tqs.penedomove.kpi.SlaPeriod;
import pt.ua.tqs.penedomove.kpi.SlaReport;
import pt.ua.tqs.penedomove.kpi.SlaTargets;
import pt.ua.tqs.penedomove.kpi.TicketSla;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ClientSlaController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "carlos@a.com", roles= "CLIENT_MANAGER")
class ClientSlaControllerTest {

    private static final LocalDate DAY= LocalDate.parse("2026-11-30");
    private static final SlaReport REPORT= new SlaReport(
            KpiPeriod.DAY,
            DAY,
            DAY,
            new SlaTargets(95.0, 90.0),
            List.of(new HubSla("HUB-01", "Centro", 91.0, true, List.of(new DayAvailability(DAY, 91.0, true)))),
            new TicketSla(10, 8, 80.0, true));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientBackofficeService service;

    @Test
    void showsAvailabilityPerHubAndDayTicketsAndTargets() throws Exception {
        // Testa: o SLA devolve período, objetivos, disponibilidade por hub e dia, e os totais de tickets.
        // Como: mocka service.sla para DAY em 2026-11-30 com REPORT (HUB-01 a 91%) e faz GET com period e date.
        // Espera: 200 e os campos targets, hubs[0], hubs[0].days[0] e tickets com os valores do relatório.
        given(service.sla("carlos@a.com", SlaPeriod.DAY, DAY)).willReturn(REPORT);

        mvc.perform(get("/api/client/sla").param("period", "DAY").param("date", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("DAY"))
                .andExpect(jsonPath("$.from").value("2026-11-30"))
                .andExpect(jsonPath("$.to").value("2026-11-30"))
                .andExpect(jsonPath("$.targets.availabilityPct").value(95.0))
                .andExpect(jsonPath("$.targets.ticketsWithinSlaPct").value(90.0))
                .andExpect(jsonPath("$.hubs[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$.hubs[0].hubName").value("Centro"))
                .andExpect(jsonPath("$.hubs[0].availabilityPct").value(91.0))
                .andExpect(jsonPath("$.hubs[0].belowTarget").value(true))
                .andExpect(jsonPath("$.hubs[0].days[0].date").value("2026-11-30"))
                .andExpect(jsonPath("$.hubs[0].days[0].availabilityPct").value(91.0))
                .andExpect(jsonPath("$.hubs[0].days[0].belowTarget").value(true))
                .andExpect(jsonPath("$.tickets.due").value(10))
                .andExpect(jsonPath("$.tickets.withinSla").value(8))
                .andExpect(jsonPath("$.tickets.withinSlaPct").value(80.0))
                .andExpect(jsonPath("$.tickets.belowTarget").value(true));
    }

    @Test
    void dateIsOptional() throws Exception {
        // Testa: o parâmetro date do SLA é opcional.
        // Como: mocka service.sla para WEEK com data null e faz GET só com period=WEEK.
        // Espera: 200.
        given(service.sla("carlos@a.com", SlaPeriod.WEEK, null)).willReturn(REPORT);

        mvc.perform(get("/api/client/sla").param("period", "WEEK")).andExpect(status().isOk());
    }

    @Test
    void periodIsRequired() throws Exception {
        // Testa: o SLA exige o parâmetro period.
        // Como: faz GET a /api/client/sla sem nenhum parâmetro.
        // Espera: 400.
        mvc.perform(get("/api/client/sla")).andExpect(status().isBadRequest());
    }

    @Test
    void monthIsNotAnSlaPeriod() throws Exception {
        // Testa: MONTH não é um período válido para o SLA.
        // Como: faz GET a /api/client/sla com period=MONTH.
        // Espera: 400.
        mvc.perform(get("/api/client/sla").param("period", "MONTH")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void otherRolesAreForbidden() throws Exception {
        // Testa: papéis diferentes de CLIENT_MANAGER não acedem ao SLA.
        // Como: a anotação @WithMockUser define o papel TECHNICIAN e faz GET com period=DAY.
        // Espera: 403.
        mvc.perform(get("/api/client/sla").param("period", "DAY")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: um pedido anónimo ao SLA é recusado.
        // Como: a anotação @WithAnonymousUser simula um utilizador anónimo e faz GET com period=DAY.
        // Espera: 401.
        mvc.perform(get("/api/client/sla").param("period", "DAY")).andExpect(status().isUnauthorized());
    }
}
