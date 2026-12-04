package pt.ua.tqs.penedomove.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@AutoConfigureMockMvc
class ClientKpiExportFlowIT {

    private static final Instant BEFORE= Instant.parse("2026-11-01T00:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private MockHttpSession session;
    private String hub;
    private String orgName;

    @BeforeEach
    void setUp() throws Exception {
        fixtures= new Fixtures(jdbc);
        orgName= "Export Flow Org " + UUID.randomUUID();
        var org= fixtures.client(orgName);
        fixtures.slaTargets(org, 95, 90);
        hub= fixtures.hub(org, 2);
        var bike= fixtures.vehicle(org, hub, "E_BIKE", "AVAILABLE");
        fixtures.createdAt(bike, BEFORE);
        fixtures.createdAt(fixtures.vehicle(org, hub, "E_BIKE", "AVAILABLE"), BEFORE);
        fixtures.trip(bike, hub, hub, Instant.parse("2026-11-02T08:00:00Z"), Instant.parse("2026-11-02T20:00:00Z"));
        fixtures.ticket(bike, Instant.parse("2026-11-02T10:00:00Z"), Instant.parse("2026-11-02T09:00:00Z"));
        session= login(org);
    }

    private MockHttpSession login(String clientId) throws Exception {
        var email= "export-" + UUID.randomUUID() + "@org.test";
        accounts.add(new Account(
                UUID.randomUUID().toString(), "Carlos", email, encoder.encode("correct-horse"),
                Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String json(String path) throws Exception {
        return mvc.perform(get(path).param("period", "DAY").param("date", "2026-11-02").session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private static String number(Object value) {
        return String.valueOf(value).replace('.', ',');
    }

    @Test
    void csvShowsTheSameValuesAsTheDashboardForThatPeriod() throws Exception {
        // Testa: o CSV exportado mostra os mesmos valores do dashboard de KPI e SLA para o dia.
        // Como: o setUp cria os dados; pede KPI e SLA em JSON e o CSV do dia 2026-11-02.
        // Espera: 200 e linhas do CSV com os mesmos valores do JSON, com decimal com vírgula.
        var usage= json("/api/client/kpis");
        var sla= json("/api/client/sla");

        var csv= mvc.perform(get("/api/client/kpis/export")
                        .param("period", "DAY").param("date", "2026-11-02").param("format", "CSV").session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"penedomove-kpis-2026-11-02-2026-11-02.csv\""))
                .andReturn().getResponse().getContentAsByteArray();
        var text= new String(csv, StandardCharsets.UTF_8);

        assertThat(text).contains("Organização;" + orgName)
                .contains("\r\n%s;%s;%s\r\n".formatted(
                        JsonPath.read(usage, "$.total.trips"),
                        JsonPath.read(usage, "$.total.minutesInUse"),
                        number(JsonPath.read(usage, "$.total.utilizationRate"))))
                .contains("%s;Hub %s;Período;%s;95,0;não".formatted(
                        hub, hub, number(JsonPath.read(sla, "$.hubs[0].availabilityPct"))))
                .contains("\r\n%s;%s;%s;90,0;não\r\n".formatted(
                        JsonPath.read(sla, "$.tickets.due"),
                        JsonPath.read(sla, "$.tickets.withinSla"),
                        number(JsonPath.read(sla, "$.tickets.withinSlaPct"))));
    }

    @Test
    void pdfIsDownloadedForAMonth() throws Exception {
        // Testa: a exportação PDF de um mês devolve um ficheiro PDF com o nome do período.
        // Como: faz GET a /api/client/kpis/export com period=MONTH, date=2026-11-02 e format=PDF na sessão do setUp.
        // Espera: 200, tipo application/pdf, nome penedomove-kpis-2026-11-01-2026-11-30.pdf e bytes iniciais %PDF-.
        var pdf= mvc.perform(get("/api/client/kpis/export")
                        .param("period", "MONTH").param("date", "2026-11-02").param("format", "PDF").session(session))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"penedomove-kpis-2026-11-01-2026-11-30.pdf\""))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
