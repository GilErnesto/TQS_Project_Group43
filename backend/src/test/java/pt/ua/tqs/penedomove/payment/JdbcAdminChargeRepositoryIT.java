package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcAdminChargeRepositoryIT {

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private AdminChargeRepository repository;

    private Fixtures fixtures;

    private record Made(String charge, String vehicle, String account, String client) {
    }

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    private Made tripCharge(String status, Instant at) {
        var name= "Charges Org " + UUID.randomUUID();
        var client= fixtures.client(name);
        var hub= fixtures.hub(client, 5);
        var vehicle= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
        var account= fixtures.user();
        var trip= fixtures.endedTrip(vehicle, hub, account, at.minusSeconds(900), at);
        return new Made(fixtures.tripCharge(account, trip, at, "4.50", status), vehicle, account, name);
    }

    @Test
    void aChargeCarriesTheUserTheVehicleAndTheClient() {
        // Testa: a listagem de cobranças do administrador.
        // Como: grava uma viagem paga de um utilizador num veículo de um cliente.
        // Espera: a linha traz tipo, valor, estado, email, veículo e cliente.
        var made= tripCharge("PAID", Instant.now());

        var row= repository.list(null).stream().filter(charge -> charge.id().equals(made.charge())).findFirst()
                .orElseThrow();

        assertThat(row.kind()).isEqualTo(ChargeKind.TRIP);
        assertThat(row.amount()).isEqualByComparingTo("4.50");
        assertThat(row.status()).isEqualTo(ChargeStatus.PAID);
        assertThat(row.userEmail()).isEqualTo(Fixtures.emailOf(made.account()));
        assertThat(row.userName()).isNotBlank();
        assertThat(row.vehicleCode()).isEqualTo(made.vehicle());
        assertThat(row.clientName()).isEqualTo(made.client());
    }

    @Test
    void theStatusFilterKeepsOnlyThatStatus() {
        // Testa: o filtro por estado.
        // Como: grava uma cobrança paga e outra pendente.
        // Espera: com PAID só a paga; sem filtro as duas.
        var paid= tripCharge("PAID", Instant.now());
        var pending= tripCharge("PENDING", Instant.now());

        var onlyPaid= repository.list(ChargeStatus.PAID).stream().map(AdminCharge::id).toList();
        var all= repository.list(null).stream().map(AdminCharge::id).toList();

        assertThat(onlyPaid).contains(paid.charge()).doesNotContain(pending.charge());
        assertThat(all).contains(paid.charge(), pending.charge());
    }

    @Test
    void theNewestChargeComesFirst() {
        // Testa: a ordem da listagem.
        // Como: grava uma cobrança de agora e outra de há uma hora.
        // Espera: a de agora aparece antes da outra.
        var older= tripCharge("PAID", Instant.now().minusSeconds(3600));
        var newer= tripCharge("PAID", Instant.now());

        var ids= repository.list(ChargeStatus.PAID).stream().map(AdminCharge::id).toList();

        assertThat(ids.indexOf(newer.charge())).isLessThan(ids.indexOf(older.charge()));
    }

    @Test
    void theListIsCapped() {
        // Testa: o limite da listagem.
        // Como: pede a lista com os dados que existirem.
        // Espera: nunca mais de 200 linhas.
        assertThat(repository.list(null)).hasSizeLessThanOrEqualTo(200);
    }
}
