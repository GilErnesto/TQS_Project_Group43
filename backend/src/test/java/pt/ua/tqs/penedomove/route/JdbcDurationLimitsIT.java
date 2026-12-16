package pt.ua.tqs.penedomove.route;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcDurationLimitsIT {

    @Autowired
    private DurationLimits limits;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void theMaximumIsTheOneOfTheRulesInForce() {
        // Testa: maximumMinutes() lê a duração máxima das regras atuais do cliente.
        // Como: base de dados real; cliente novo com regras, primeiro sem mexer na duração e depois com 45 minutos.
        // Espera: 120, o valor por omissão, e depois 45.
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Route limits");
        fixtures.permissions(client);
        assertThat(limits.maximumMinutes(client)).contains(120);

        fixtures.maximumDuration(client, 45);

        assertThat(limits.maximumMinutes(client)).contains(45);
    }

    @Test
    void aClientWithoutRulesHasNoMaximum() {
        // Testa: um cliente que ainda não definiu regras.
        // Como: base de dados real; cliente acabado de criar.
        // Espera: vazio.
        assertThat(limits.maximumMinutes(new Fixtures(jdbc).client("No rules"))).isEmpty();
    }
}
