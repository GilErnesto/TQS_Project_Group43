package pt.ua.tqs.penedomove.kpi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.kpi.SlaRepository.HubAvailability;
import pt.ua.tqs.penedomove.kpi.SlaRepository.Interval;
import pt.ua.tqs.penedomove.kpi.SlaRepository.TicketCounts;
import pt.ua.tqs.penedomove.testdata.Fixtures;
import pt.ua.tqs.penedomove.vehicle.OpenTickets;

@SpringBootTest
@Transactional
class JdbcSlaRepositoryIT {

    private static final Instant START= Instant.parse("2026-11-02T00:00:00Z");
    private static final Instant END= Instant.parse("2026-11-03T00:00:00Z");
    private static final Instant BEFORE= Instant.parse("2026-11-01T00:00:00Z");

    @Autowired
    private SlaRepository repository;

    @Autowired
    private OpenTickets openTickets;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;
    private String client;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
        client= fixtures.client("SLA Org");
    }

    private Instant at(String time) {
        return Instant.parse("2026-11-02T" + time + ":00Z");
    }

    private String vehicle(String hub, String state, Instant createdAt) {
        var code= fixtures.vehicle(client, hub, "E_BIKE", state);
        fixtures.createdAt(code, createdAt);
        return code;
    }

    private HubAvailability hub(String code, Interval... intervals) {
        return new HubAvailability(code, "Hub " + code, List.of(intervals));
    }

    @Test
    void availableTimeFollowsTheStateHistoryAtTheHub() {
        // Testa: que o tempo disponível de um hub segue o histórico de estados do veículo.
        // Como: base de dados real; veículo AVAILABLE no hub, UNAVAILABLE às 06:00 e AVAILABLE às 18:00; lê o dia 2 de novembro.
        // Espera: o hub tem os intervalos de 00:00 às 06:00 e de 18:00 até ao fim do dia.
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "AVAILABLE", BEFORE);
        fixtures.stateChange(bike, "AVAILABLE", "UNAVAILABLE", hub, at("06:00"));
        fixtures.stateChange(bike, "UNAVAILABLE", "AVAILABLE", hub, at("18:00"));

        assertThat(repository.availability(client, START, END)).containsExactly(
                hub(hub, new Interval(START, at("06:00")), new Interval(at("18:00"), END)));
    }

    @Test
    void overlappingAvailableVehiclesAreMergedIntoOneInterval() {
        // Testa: que intervalos disponíveis de dois veículos que se sobrepõem se juntam num só.
        // Como: base de dados real; dois veículos no mesmo hub, disponíveis das 08:00 às 12:00 e das 10:00 às 14:00.
        // Espera: o hub tem um único intervalo das 08:00 às 14:00.
        var hub= fixtures.hub(client, 5);
        var first= vehicle(hub, "UNAVAILABLE", BEFORE);
        var second= vehicle(hub, "UNAVAILABLE", BEFORE);
        fixtures.stateChange(first, "UNAVAILABLE", "AVAILABLE", hub, at("08:00"));
        fixtures.stateChange(first, "AVAILABLE", "UNAVAILABLE", hub, at("12:00"));
        fixtures.stateChange(second, "UNAVAILABLE", "AVAILABLE", hub, at("10:00"));
        fixtures.stateChange(second, "AVAILABLE", "MAINTENANCE", hub, at("14:00"));

        assertThat(repository.availability(client, START, END)).containsExactly(
                hub(hub, new Interval(at("08:00"), at("14:00"))));
    }

    @Test
    void vehicleWithoutHistoryKeepsItsCurrentStateSinceItWasCreated() {
        // Testa: que um veículo sem histórico conta com o estado atual desde a sua criação.
        // Como: base de dados real; veículo AVAILABLE criado às 12:00 e veículo MAINTENANCE criado antes do período, sem mudanças.
        // Espera: só o veículo disponível conta, das 12:00 ao fim do dia.
        var hub= fixtures.hub(client, 5);
        vehicle(hub, "AVAILABLE", at("12:00"));
        vehicle(hub, "MAINTENANCE", BEFORE);

        assertThat(repository.availability(client, START, END)).containsExactly(hub(hub, new Interval(at("12:00"), END)));
    }

    @Test
    void beforeTheFirstChangeTheVehicleWasInItsPreviousStateAtThatHub() {
        // Testa: que antes da primeira mudança registada o veículo estava no estado anterior, no hub.
        // Como: base de dados real; veículo MAINTENANCE criado antes do período e mudança de AVAILABLE para MAINTENANCE às 09:00.
        // Espera: o hub tem disponibilidade de 00:00 às 09:00, quando o veículo ainda estava AVAILABLE.
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "MAINTENANCE", BEFORE);
        fixtures.stateChange(bike, "AVAILABLE", "MAINTENANCE", hub, at("09:00"));

        assertThat(repository.availability(client, START, END)).containsExactly(hub(hub, new Interval(START, at("09:00"))));
    }

    @Test
    void availabilityMovesWithTheVehicleToAnotherHub() {
        // Testa: que a disponibilidade acompanha o veículo quando passa para outro hub.
        // Como: base de dados real; veículo disponível no hub Centro, indisponível às 10:00 sem hub e disponível às 11:00 na praia.
        // Espera: o Centro tem intervalo até às 10:00 e a praia tem intervalo das 11:00 ao fim do dia, em qualquer ordem.
        var centre= fixtures.hub(client, 5);
        var beach= fixtures.hub(client, 5);
        var bike= vehicle(centre, "AVAILABLE", BEFORE);
        fixtures.stateChange(bike, "AVAILABLE", "UNAVAILABLE", null, at("10:00"));
        fixtures.stateChange(bike, "UNAVAILABLE", "AVAILABLE", beach, at("11:00"));

        assertThat(repository.availability(client, START, END)).containsExactlyInAnyOrder(
                hub(centre, new Interval(START, at("10:00"))),
                hub(beach, new Interval(at("11:00"), END)));
    }

    @Test
    void listsHubsWithoutAvailableVehiclesAndLeavesOutOtherClients() {
        // Testa: que aparecem os hubs sem veículos disponíveis e ficam de fora os hubs de outros clientes.
        // Como: base de dados real; hub vazio do cliente e hub de outro cliente com veículo disponível; consulta o cliente.
        // Espera: só o hub vazio aparece, sem intervalos.
        var empty= fixtures.hub(client, 5);
        var other= fixtures.client("Other SLA Org");
        var theirs= fixtures.hub(other, 5);
        var theirBike= fixtures.vehicle(other, theirs, "E_BIKE", "AVAILABLE");
        fixtures.createdAt(theirBike, BEFORE);

        assertThat(repository.availability(client, START, END)).containsExactly(hub(empty));
    }

    @Test
    void ticketsDueInThePeriodCountClosedOnTimeAgainstLateOrStillOpen() {
        // Testa: que os tickets com prazo no período contam os fechados a tempo, à parte dos atrasados ou abertos.
        // Como: base de dados real; seis tickets no hub (a tempo, no prazo exato, atrasado, em aberto, antes e no fim do período) e um de outro cliente.
        // Espera: TicketCounts com 4 tickets com prazo no período e 2 fechados dentro do prazo.
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "AVAILABLE", BEFORE);
        fixtures.ticket(bike, at("10:00"), at("09:00"));
        fixtures.ticket(bike, at("11:00"), at("11:00"));
        fixtures.ticket(bike, at("12:00"), at("13:00"));
        fixtures.ticket(bike, at("14:00"), null);
        fixtures.ticket(bike, BEFORE, BEFORE);
        fixtures.ticket(bike, END, END);
        var other= fixtures.client("Other SLA Org");
        var theirs= fixtures.hub(other, 5);
        fixtures.ticket(fixtures.vehicle(other, theirs, "E_BIKE", "AVAILABLE"), at("10:00"), at("09:00"));

        assertThat(repository.tickets(client, START, END)).isEqualTo(new TicketCounts(4, 2));
    }

    @Test
    void aTicketClosedByTheAdminInTimeDoesNotChangeTheTicketSla() {
        // Testa: um ticket fechado pelo administrador dentro do prazo não conta, nem como devido nem como cumprido.
        // Como: base de dados real; um ticket cumprido e um atrasado dão 1 em 2; o admin fecha outros dois, um antes
        // do prazo e outro no instante do prazo.
        // Espera: TicketCounts continua com 2 devidos e 1 cumprido.
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "AVAILABLE", BEFORE);
        fixtures.ticket(bike, at("10:00"), at("09:00"));
        fixtures.ticket(bike, at("12:00"), at("13:00"));
        assertThat(repository.tickets(client, START, END)).isEqualTo(new TicketCounts(2, 1));

        fixtures.openTicket(bike, "BLOCKING", at("16:00"));
        openTickets.closeOpenTicket(bike, "Fechado pelo administrador", at("15:00"));
        fixtures.openTicket(bike, "BLOCKING", at("17:00"));
        openTickets.closeOpenTicket(bike, "Fechado pelo administrador", at("17:00"));

        assertThat(repository.tickets(client, START, END)).isEqualTo(new TicketCounts(2, 1));
    }

    @Test
    void aTicketClosedByTheAdminAfterItsDeadlineStillCountsAsMissed() {
        // Testa: o fecho do administrador não apaga um SLA que já estava falhado.
        // Como: base de dados real; um ticket cumprido; o admin fecha outro uma hora depois do prazo.
        // Espera: TicketCounts com 2 devidos e 1 cumprido, antes e depois do fecho.
        var hub= fixtures.hub(client, 5);
        var bike= vehicle(hub, "AVAILABLE", BEFORE);
        fixtures.ticket(bike, at("10:00"), at("09:00"));
        fixtures.openTicket(bike, "BLOCKING", at("16:00"));
        assertThat(repository.tickets(client, START, END)).isEqualTo(new TicketCounts(2, 1));

        openTickets.closeOpenTicket(bike, "Fechado pelo administrador", at("17:00"));

        assertThat(repository.tickets(client, START, END)).isEqualTo(new TicketCounts(2, 1));
    }

    @Test
    void targetsAreTheOnesAgreedWithTheClient() {
        // Testa: que as metas de disponibilidade e de tickets são as acordadas com o cliente.
        // Como: base de dados real; grava as metas 95 e 90 para o cliente com Fixtures e lê-as pelo repositório.
        // Espera: SlaTargets com 95.0 e 90.0.
        fixtures.slaTargets(client, 95, 90);

        assertThat(repository.targets(client)).isEqualTo(new SlaTargets(95.0, 90.0));
    }

    @Test
    void clientWithoutAgreedTargetsHasNone() {
        // Testa: que um cliente sem metas acordadas devolve metas vazias.
        // Como: base de dados real; lê as metas do cliente criado pelos fixtures, sem metas gravadas.
        // Espera: SlaTargets com null nas duas metas.
        assertThat(repository.targets(client)).isEqualTo(new SlaTargets(null, null));
    }

    @Test
    void hubRemovedBeforeThePeriodIsLeftOutButOneRemovedDuringItStays() {
        // Testa: que um hub removido antes do período fica de fora, mas o removido durante o período continua.
        // Como: base de dados real; dois hubs, um removido a 2 de novembro à meia-noite e outro às 12:00; consulta o dia.
        // Espera: só o hub removido às 12:00 aparece na lista de códigos.
        var gone= fixtures.hub(client, 5);
        var closing= fixtures.hub(client, 5);
        fixtures.removeHub(gone, START);
        fixtures.removeHub(closing, at("12:00"));

        assertThat(repository.availability(client, START, END)).extracting(HubAvailability::hubCode)
                .containsExactly(closing);
    }
}
