package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;
import pt.ua.tqs.penedomove.kpi.SlaService;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.VehicleMaintenance;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * US10.1 end to end, through HTTP and the real database. Not transactional: each test makes its own client, hub and
 * vehicles with random codes, so the data left behind does not affect other tests. Uses the default context, so it
 * shares the cached Spring context (and its connection pool) with the other integration tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MaintenanceTicketFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TelemetryHandler telemetry;

    private final JsonMapper json= JsonMapper.builder().build();

    private Fixtures fixtures;
    private String client;
    private String hub;
    private String technician;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("Maintenance Flow Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_BIKE:TOURIST", "E_SCOOTER:TOURIST");
        hub= fixtures.hub(client, 10);
        technician= fixtures.technician();
    }

    private String vehicle(String state) {
        return fixtures.vehicle(client, hub, "E_SCOOTER", state);
    }

    private ResultActions openTicket(String vehicle, String fault, String severity) throws Exception {
        return mvc.perform(post("/api/technician/tickets").with(csrf()).with(user(technician).roles("TECHNICIAN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleCode\":\"%s\",\"faultCode\":\"%s\",\"severity\":\"%s\"}".formatted(vehicle, fault, severity)));
    }

    private ResultActions openTicketFromAlert(String alertId, String severity) throws Exception {
        return mvc.perform(post("/api/technician/alerts/%s/ticket".formatted(alertId)).with(csrf())
                .with(user(technician).roles("TECHNICIAN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"severity\":\"%s\"}".formatted(severity)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String state(String vehicle) {
        return jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(vehicle).query(String.class).single();
    }

    private void reports(String vehicle, int battery, String fault) {
        telemetry.handle(new TelemetryReading(vehicle, Instant.now(), battery, 40.64, -8.65, hub, true, fault));
    }

    private String alertOf(String vehicle) {
        return jdbc.sql("""
                        SELECT CAST(a.id AS text) FROM fault_alert a JOIN vehicle v ON v.id = a.vehicle_id
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
    }

    @Test
    void manualBlockingTicketIsDueIn24HoursAndPutsTheVehicleInMaintenance() throws Exception {
        // Testa: AC1, AC2, AC3 e AC4 no caso manual, com severidade BLOCKING.
        // Como: veículo AVAILABLE no hub do teste; o técnico faz POST /api/technician/tickets e depois GET do ticket.
        // Espera: 201 com o veículo, o hub, BRAKE, BLOCKING, OPEN e prazo = openedAt + 24 h; o GET devolve o mesmo; o veículo fica em MAINTENANCE com a causa TICKET registada em nome do técnico.
        var vehicle= vehicle("AVAILABLE");

        var created= body(openTicket(vehicle, "BRAKE", "BLOCKING").andExpect(status().isCreated()));

        assertThat(created.get("vehicleCode").asString()).isEqualTo(vehicle);
        assertThat(created.get("hubCode").asString()).isEqualTo(hub);
        assertThat(created.get("faultCode").asString()).isEqualTo("BRAKE");
        assertThat(created.get("severity").asString()).isEqualTo("BLOCKING");
        assertThat(created.get("status").asString()).isEqualTo("OPEN");
        var openedAt= Instant.parse(created.get("openedAt").asString());
        assertThat(Instant.parse(created.get("slaDeadline").asString())).isEqualTo(openedAt.plus(Duration.ofHours(24)));
        var read= body(mvc.perform(get("/api/technician/tickets/" + created.get("id").asString())
                        .with(user(technician).roles("TECHNICIAN")))
                .andExpect(status().isOk()));
        assertThat(read).isEqualTo(created);
        assertThat(state(vehicle)).isEqualTo("MAINTENANCE");
        var change= jdbc.sql("""
                        SELECT c.from_state || '>' || c.to_state || ' ' || c.cause || ' ' || a.email
                        FROM vehicle_state_change c
                        JOIN vehicle v ON v.id = c.vehicle_id
                        JOIN account a ON a.id = c.changed_by
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
        assertThat(change).isEqualTo("AVAILABLE>MAINTENANCE TICKET " + technician);
    }

    @Test
    void minorTicketFromAnAlertInheritsTheAlertAndClosesIt() throws Exception {
        // Testa: AC1 a partir do alerta (Epic 6), com severidade MINOR; o 501 deixou de existir.
        // Como: o veículo reporta a falha BRAKE por telemetria (fica em MAINTENANCE e gera um alerta); o técnico abre o ticket a partir do alerta e depois tenta outra vez.
        // Espera: 200 com o alerta TICKETED e o ticketId; o ticket tem o veículo, o hub, BRAKE, MINOR e prazo de 72 h; o alerta sai da lista de abertos; a segunda tentativa dá 409.
        var vehicle= vehicle("AVAILABLE");
        reports(vehicle, 90, "BRAKE");
        assertThat(state(vehicle)).isEqualTo("MAINTENANCE");
        var alert= alertOf(vehicle);

        var ticketed= body(openTicketFromAlert(alert, "MINOR").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TICKETED")));

        var ticketId= ticketed.get("ticketId").asString();
        var ticket= body(mvc.perform(get("/api/technician/tickets/" + ticketId).with(user(technician).roles("TECHNICIAN")))
                .andExpect(status().isOk()));
        assertThat(ticket.get("vehicleCode").asString()).isEqualTo(vehicle);
        assertThat(ticket.get("hubCode").asString()).isEqualTo(hub);
        assertThat(ticket.get("faultCode").asString()).isEqualTo("BRAKE");
        assertThat(ticket.get("severity").asString()).isEqualTo("MINOR");
        assertThat(Instant.parse(ticket.get("slaDeadline").asString()))
                .isEqualTo(Instant.parse(ticket.get("openedAt").asString()).plus(Duration.ofHours(72)));
        mvc.perform(get("/api/technician/alerts").with(user(technician).roles("TECHNICIAN")))
                .andExpect(jsonPath("$[*].id", not(hasItem(alert))));
        openTicketFromAlert(alert, "MINOR").andExpect(status().isConflict());
        assertThat(state(vehicle)).isEqualTo("MAINTENANCE");
    }

    @Test
    void secondTicketForTheSameVehicleIsRefusedWithTheOpenTicketId() throws Exception {
        // Testa: um ticket aberto por veículo, pelo caminho manual.
        // Como: o técnico abre um ticket e depois pede outro para o mesmo veículo.
        // Espera: 409 com {"message"} que inclui o id do primeiro ticket; só existe um ticket na BD.
        var vehicle= vehicle("AVAILABLE");
        var first= body(openTicket(vehicle, "BRAKE", "BLOCKING").andExpect(status().isCreated())).get("id").asString();

        openTicket(vehicle, "LIGHT", "MINOR")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle already has an open ticket: " + first));
        assertThat(jdbc.sql("SELECT count(*) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?")
                .params(vehicle).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void alertOfAVehicleThatAlreadyHasATicketIsClosedByItAndRefusesAnother() throws Exception {
        // Testa: decisão do PO, um alerta cujo veículo já tem ticket aberto não abre outro.
        // Como: o veículo reporta uma falha (alerta aberto); o técnico abre um ticket manual; depois tenta abrir a partir do alerta.
        // Espera: o ticket manual já deixou o alerta TICKETED com o seu id; abrir outro dá 409 e não cria um segundo ticket.
        var vehicle= vehicle("AVAILABLE");
        reports(vehicle, 90, "MOTOR");
        var alert= alertOf(vehicle);
        var manual= body(openTicket(vehicle, "MOTOR", "BLOCKING").andExpect(status().isCreated())).get("id").asString();

        openTicketFromAlert(alert, "MINOR").andExpect(status().isConflict());

        var alertState= jdbc.sql("SELECT status || ' ' || coalesce(CAST(ticket_id AS text), '-') FROM fault_alert WHERE id = CAST(? AS uuid)")
                .params(alert).query(String.class).single();
        assertThat(alertState).isEqualTo("TICKETED " + manual);
        assertThat(jdbc.sql("SELECT count(*) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?")
                .params(vehicle).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void telemetryWithoutFaultDoesNotBringTheVehicleBackWhileTheTicketIsOpen() throws Exception {
        // Testa: AC4, a telemetria não tira o veículo de MAINTENANCE com ticket aberto.
        // Como: veículo AVAILABLE; o técnico abre um ticket; chega uma leitura com 90% de bateria e sem falha.
        // Espera: o veículo continua em MAINTENANCE.
        var vehicle= vehicle("AVAILABLE");
        openTicket(vehicle, "BRAKE", "MINOR").andExpect(status().isCreated());

        reports(vehicle, 90, null);

        assertThat(state(vehicle)).isEqualTo("MAINTENANCE");
    }

    @Test
    void vehicleLeavesTheSearchWhileInMaintenance() throws Exception {
        // Testa: AC4, "cannot be booked": o veículo deixa de aparecer na pesquisa de veículos disponíveis.
        // Como: um utilizador pesquisa o hub do teste antes e depois de o técnico abrir um ticket para o veículo.
        // Espera: antes aparece; depois não.
        var vehicle= vehicle("AVAILABLE");
        var rider= fixtures.user() + "@rider.test";
        var search= get("/api/user/vehicles/search").param("hubCode", hub).with(user(rider).roles("USER"));
        mvc.perform(search).andExpect(status().isOk()).andExpect(jsonPath("$[0].vehicles[*].code", hasItem(vehicle)));

        openTicket(vehicle, "BRAKE", "BLOCKING").andExpect(status().isCreated());

        mvc.perform(search).andExpect(status().isOk()).andExpect(jsonPath("$[*].vehicles[*].code", not(hasItem(vehicle))));
    }

    @Test
    void adminReturningAVehicleFromMaintenanceClosesItsOpenTicket() throws Exception {
        // Testa: AC4 reformulado, o admin que devolve ao serviço um veículo em manutenção fecha o ticket aberto.
        // Como: o técnico abre um ticket BLOCKING; o admin pede AVAILABLE para o veículo.
        // Espera: 200, o veículo fica AVAILABLE e o ticket fica CLOSED.
        var vehicle= vehicle("AVAILABLE");
        openTicket(vehicle, "BRAKE", "BLOCKING").andExpect(status().isCreated());
        var admin= user("admin").roles("ADMIN");

        mvc.perform(post("/api/admin/vehicles/%s/state".formatted(vehicle)).with(csrf()).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"state\":\"AVAILABLE\"}"))
                .andExpect(status().isOk());
        assertThat(state(vehicle)).isEqualTo("AVAILABLE");
        assertThat(jdbc.sql("""
                        SELECT t.status FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id WHERE v.code = ?""")
                .params(vehicle).query(String.class).single()).isEqualTo("CLOSED");
    }

    @Test
    void reservedVehicleGoesToMaintenanceAndInUseVehicleIsRefused() throws Exception {
        // Testa: decisões do PO para veículos RESERVED e IN_USE.
        // Como: o técnico abre um ticket para um veículo RESERVED e outro para um IN_USE.
        // Espera: o RESERVED passa a MAINTENANCE (201); o IN_USE dá 409 com a mensagem combinada e continua IN_USE.
        var reserved= vehicle("RESERVED");
        var inUse= vehicle("IN_USE");

        openTicket(reserved, "BRAKE", "MINOR").andExpect(status().isCreated());
        openTicket(inUse, "BRAKE", "BLOCKING")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The vehicle is in use; open the ticket after the trip ends."));

        assertThat(state(reserved)).isEqualTo("MAINTENANCE");
        assertThat(state(inUse)).isEqualTo("IN_USE");
    }

    @Test
    void retiredOrUnknownVehicleCannotHaveATicket() throws Exception {
        // Testa: veículos RETIRED e inexistentes.
        // Como: o técnico pede um ticket para um veículo RETIRED e para o código NOPE-404.
        // Espera: 409 para o retirado (que continua RETIRED) e 404 com {"message"} para o inexistente.
        var retired= vehicle("RETIRED");

        openTicket(retired, "BRAKE", "MINOR").andExpect(status().isConflict());
        openTicket("NOPE-404", "BRAKE", "MINOR")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Vehicle not found"));
        assertThat(state(retired)).isEqualTo("RETIRED");
    }

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private VehicleMaintenance vehicles;

    @Autowired
    private SlaPolicy sla;

    @Autowired
    private SlaService slaKpi;

    @Test
    void slaKpiCountsTheTicketsOpenedByTheNewService() {
        // Testa: compatibilidade com o KPI de SLA da US2.x (JdbcSlaRepository/SlaService).
        // Como: o service de tickets com relógio fixo abre um BLOCKING a 2026-11-02 08:00 (prazo 03/11 08:00) e um MINOR a 2026-11-01 09:00 (prazo 04/11 09:00); o primeiro é fechado por SQL a 02/11 20:00 (fechar é da US10.4).
        // Espera: o relatório da semana de 2026-11-02 do cliente conta 2 tickets devidos e 1 dentro do SLA (50%).
        var blocking= vehicle("AVAILABLE");
        var minor= vehicle("AVAILABLE");
        var opened= new MaintenanceTicketService(tickets, vehicles, sla,
                Clock.fixed(Instant.parse("2026-11-02T08:00:00Z"), ZoneOffset.UTC), event -> { })
                .open(technician, new OpenTicketRequest(blocking, "BRAKE", Severity.BLOCKING));
        new MaintenanceTicketService(tickets, vehicles, sla, Clock.fixed(Instant.parse("2026-11-01T09:00:00Z"), ZoneOffset.UTC),
                event -> { })
                .open(technician, new OpenTicketRequest(minor, "LIGHT", Severity.MINOR));
        jdbc.sql("""
                UPDATE maintenance_ticket SET status = 'CLOSED', billing = 'FREE', closed_at = '2026-11-02T20:00:00Z'
                WHERE id = CAST(? AS uuid)""").params(opened.id()).update();

        var report= slaKpi.report(client, KpiPeriod.WEEK, LocalDate.parse("2026-11-02"));

        assertThat(report.tickets().due()).isEqualTo(2);
        assertThat(report.tickets().withinSla()).isEqualTo(1);
        assertThat(report.tickets().withinSlaPct()).isEqualTo(50.0);
    }
}
