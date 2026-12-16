package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * US10.5 end to end, through HTTP and the real database. Each test makes its own client, hub, vehicle, trips and
 * ticket, so it only looks at its own rows.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TicketBillingFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private final JsonMapper json= JsonMapper.builder().build();

    private Fixtures fixtures;
    private Fixtures.Staff admin;
    private String hub;
    private String vehicle;
    private Instant now;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        admin= fixtures.staff("Rui", "ADMIN", "ACTIVE");
        var client= fixtures.client("Billing flow " + UUID.randomUUID());
        hub= fixtures.hub(client, 10);
        vehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        now= Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private void trip(Duration ago) {
        var started= now.minus(ago);
        fixtures.trip(vehicle, hub, hub, started, started.plus(Duration.ofHours(1)));
    }

    private String closedTicketOpenedTwoDaysAgo() {
        fixtures.ticket(vehicle, now.minus(Duration.ofDays(1)), now.minus(Duration.ofHours(30)));
        return ticket();
    }

    private String ticket() {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM maintenance_ticket t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ?""")
                .params(vehicle).query(String.class).single();
    }

    private String tripStartedAgo(Duration ago) {
        return jdbc.sql("""
                        SELECT CAST(t.id AS text) FROM trip t JOIN vehicle v ON v.id = t.vehicle_id
                        WHERE v.code = ? AND t.started_at = CAST(? AS timestamptz)""")
                .params(vehicle, java.sql.Timestamp.from(now.minus(ago))).query(String.class).single();
    }

    private MvcResult mark(String ticket, String body, Fixtures.Staff who, String role) throws Exception {
        return mvc.perform(put("/api/admin/tickets/%s/billing".formatted(ticket)).with(csrf())
                        .with(user(who.email()).roles(role)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn();
    }

    private MvcResult markAsAdmin(String ticket, String billing) throws Exception {
        return mark(ticket, "{\"billing\": \"%s\"}".formatted(billing), admin, "ADMIN");
    }

    private JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString());
    }

    private String storedBilling(String ticket) {
        return jdbc.sql("SELECT billing FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(ticket).query(String.class).optional().orElse(null);
    }

    private String storedTrip(String ticket) {
        return jdbc.sql("SELECT CAST(charged_trip_id AS text) FROM maintenance_ticket WHERE id = CAST(? AS uuid)")
                .params(ticket).query(String.class).optional().orElse(null);
    }

    @Test
    void chargedRepairIsLinkedToTheLastTripBeforeTheTicketWasOpenedAndItsUser() throws Exception {
        // Testa: US10.5 AC2 de ponta a ponta, escolher a viagem certa e mostrar o utilizador.
        // Como: três viagens do veículo há 5, 3 e 1 dias; o ticket abriu há 2 dias e está fechado; o admin marca-o como cobrado.
        // Espera: 200; billing CHARGED ligado à viagem de há 3 dias (a última antes da abertura), na BD e na resposta, com o id da conta que a fez.
        trip(Duration.ofDays(5));
        trip(Duration.ofDays(3));
        trip(Duration.ofDays(1));
        var ticket= closedTicketOpenedTwoDaysAgo();
        var expected= tripStartedAgo(Duration.ofDays(3));

        var result= markAsAdmin(ticket, "CHARGED");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        var answer= body(result);
        assertThat(answer.get("billing").asString()).isEqualTo("CHARGED");
        assertThat(answer.get("chargedTrip").get("id").asString()).isEqualTo(expected);
        var rider= jdbc.sql("SELECT CAST(account_id AS text) FROM trip WHERE id = CAST(? AS uuid)")
                .params(expected).query(String.class).single();
        assertThat(answer.get("chargedTrip").get("user").get("id").asString()).isEqualTo(rider);
        assertThat(storedBilling(ticket)).isEqualTo("CHARGED");
        assertThat(storedTrip(ticket)).isEqualTo(expected);
    }

    @Test
    void markingTheRepairFreeAgainClearsTheLinkedTrip() throws Exception {
        // Testa: AC1, o admin pode corrigir a decisão.
        // Como: ticket marcado como cobrado e depois como grátis.
        // Espera: 200 nos dois; no fim billing FREE sem viagem, na BD e na resposta.
        trip(Duration.ofDays(3));
        var ticket= closedTicketOpenedTwoDaysAgo();
        markAsAdmin(ticket, "CHARGED");

        var result= markAsAdmin(ticket, "FREE");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(result).get("billing").asString()).isEqualTo("FREE");
        assertThat(body(result).get("chargedTrip").isNull()).isTrue();
        assertThat(storedBilling(ticket)).isEqualTo("FREE");
        assertThat(storedTrip(ticket)).isNull();
    }

    @Test
    void closedTicketStartsAsFreeUntilTheAdminDecides() throws Exception {
        // Testa: o valor por defeito deixado pela US10.4 mantém-se se o admin nada decidir.
        // Como: ticket fechado, sem nenhuma marcação do admin.
        // Espera: billing FREE e nenhuma viagem ligada.
        var ticket= closedTicketOpenedTwoDaysAgo();

        assertThat(storedBilling(ticket)).isEqualTo("FREE");
        assertThat(storedTrip(ticket)).isNull();
    }

    @Test
    void ticketThatIsNotClosedCannotBeMarked() throws Exception {
        // Testa: só um ticket fechado é marcado como grátis ou cobrado.
        // Como: ticket OPEN do veículo; o admin tenta marcá-lo como cobrado.
        // Espera: 409 com a mensagem; o ticket continua sem billing nem viagem.
        trip(Duration.ofDays(5));
        var ticket= fixtures.openTicket(vehicle, "BLOCKING", now.plus(Duration.ofHours(5)));

        var result= markAsAdmin(ticket, "CHARGED");

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(body(result).get("message").asString()).isEqualTo("Only a closed ticket can be marked free or charged.");
        assertThat(storedBilling(ticket)).isNull();
        assertThat(storedTrip(ticket)).isNull();
    }

    @Test
    void vehicleWithoutATripBeforeTheTicketCannotBeCharged() throws Exception {
        // Testa: um reparo cobrado precisa de uma viagem anterior ao ticket.
        // Como: o veículo só tem uma viagem, depois de o ticket abrir; o admin marca-o como cobrado.
        // Espera: 409 com a mensagem; o ticket continua grátis e sem viagem.
        trip(Duration.ofHours(10));
        var ticket= closedTicketOpenedTwoDaysAgo();

        var result= markAsAdmin(ticket, "CHARGED");

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(body(result).get("message").asString())
                .isEqualTo("The vehicle has no trip before this ticket, so the repair cannot be charged.");
        assertThat(storedBilling(ticket)).isEqualTo("FREE");
        assertThat(storedTrip(ticket)).isNull();
    }

    @Test
    void unknownTicketIs404() throws Exception {
        // Testa: um ticket que não existe, ou um id que nem é um UUID.
        // Como: PUT com um UUID novo e com "x".
        // Espera: 404 nos dois.
        assertThat(markAsAdmin(UUID.randomUUID().toString(), "FREE").getResponse().getStatus()).isEqualTo(404);
        assertThat(markAsAdmin("x", "FREE").getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void aTechnicianCannotMarkTheRepair() throws Exception {
        // Testa: só o admin decide se o reparo é grátis ou cobrado.
        // Como: um técnico tenta marcar um ticket fechado como cobrado.
        // Espera: 403 e o ticket continua grátis.
        trip(Duration.ofDays(3));
        var ticket= closedTicketOpenedTwoDaysAgo();
        var technician= fixtures.staff("Sofia", "TECHNICIAN", "ACTIVE");

        var result= mark(ticket, "{\"billing\": \"CHARGED\"}", technician, "TECHNICIAN");

        assertThat(result.getResponse().getStatus()).isEqualTo(403);
        assertThat(storedBilling(ticket)).isEqualTo("FREE");
    }

    @Test
    void closedTicketListShowsTheDecisionAndTheChargedUser() throws Exception {
        // Testa: GET /api/admin/closed-tickets depois de o admin cobrar o reparo.
        // Como: viagem há 3 dias, ticket fechado aberto há 2 dias, marcado como cobrado; depois o admin lista os fechados.
        // Espera: 200; o ticket aparece com billing CHARGED e a viagem com o utilizador que a fez.
        trip(Duration.ofDays(3));
        var ticket= closedTicketOpenedTwoDaysAgo();
        markAsAdmin(ticket, "CHARGED");
        var rider= jdbc.sql("SELECT CAST(account_id AS text) FROM trip WHERE id = CAST(? AS uuid)")
                .params(tripStartedAgo(Duration.ofDays(3))).query(String.class).single();

        var result= mvc.perform(get("/api/admin/closed-tickets").with(user(admin.email()).roles("ADMIN"))).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode listed= null;
        for (var item : body(result)) {
            if (item.get("id").asString().equals(ticket)) {
                listed= item;
            }
        }
        assertThat(listed).isNotNull();
        assertThat(listed.get("vehicleCode").asString()).isEqualTo(vehicle);
        assertThat(listed.get("billing").asString()).isEqualTo("CHARGED");
        assertThat(listed.get("chargedTrip").get("user").get("id").asString()).isEqualTo(rider);
    }
}
