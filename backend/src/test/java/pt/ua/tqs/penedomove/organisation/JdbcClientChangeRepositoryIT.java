package pt.ua.tqs.penedomove.organisation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcClientChangeRepositoryIT {

    private static final String ADMIN= "admin";
    private static final ClientTerms SIGNED= new ClientTerms(
            "Junta de Cacia", ClientType.PARISH_COUNCIL, new BigDecimal("95"), new BigDecimal("90"), new BigDecimal("10"));
    private static final ClientTerms RENEGOTIATED= new ClientTerms(
            "Junta de Cacia", ClientType.PARISH_COUNCIL, new BigDecimal("97.5"), new BigDecimal("90"), new BigDecimal("12.25"));

    @Autowired
    private ClientChangeRepository repository;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    @Test
    void keepsEveryChangeOfAClientNewestFirstWithItsTermsAndAuthor() {
        // Testa: que o histórico de um cliente guarda cada alteração, com termos, autor e hora.
        // Como: cria cliente, adiciona CREATED, UPDATED e REMOVED às 09:00, 10:00 e 11:00, e lista por cliente.
        // Espera: a lista tem REMOVED, UPDATED e CREATED por esta ordem, com os termos guardados.
        var client= fixtures.client("Change Org");
        var created= new ClientChange(client, ClientChangeAction.CREATED, null, SIGNED, ADMIN,
                Instant.parse("2026-12-01T09:00:00Z"));
        var updated= new ClientChange(client, ClientChangeAction.UPDATED, SIGNED, RENEGOTIATED, ADMIN,
                Instant.parse("2026-12-01T10:00:00Z"));
        var removed= new ClientChange(client, ClientChangeAction.REMOVED, RENEGOTIATED, null, ADMIN,
                Instant.parse("2026-12-01T11:00:00Z"));

        repository.add(created);
        repository.add(updated);
        repository.add(removed);

        assertThat(repository.list(client)).containsExactly(removed, updated, created);
    }

    @Test
    void listsOnlyTheChosenClientOrEveryClientWhenNoneIsChosen() {
        // Testa: que a listagem filtra por cliente e, sem cliente, devolve as alterações de todos.
        // Como: cria dois clientes com um CREATED cada e lista com o primeiro cliente e com null.
        // Espera: com o primeiro cliente só a sua alteração; sem filtro, as duas, da mais recente.
        var first= fixtures.client("First Change Org");
        var second= fixtures.client("Second Change Org");
        var ofFirst= new ClientChange(first, ClientChangeAction.CREATED, null, SIGNED, ADMIN,
                Instant.parse("2026-12-01T09:00:00Z"));
        var ofSecond= new ClientChange(second, ClientChangeAction.CREATED, null, RENEGOTIATED, ADMIN,
                Instant.parse("2026-12-01T09:30:00Z"));
        repository.add(ofFirst);
        repository.add(ofSecond);

        assertThat(repository.list(first)).containsExactly(ofFirst);
        assertThat(repository.list(null)).containsSubsequence(ofSecond, ofFirst);
    }

    @Test
    void unknownOrMalformedClientHasNoChanges() {
        // Testa: que um cliente desconhecido ou com id mal formado não tem alterações.
        // Como: lista com um UUID aleatório e depois com o texto "not-a-uuid".
        // Espera: lista vazia nos dois casos.
        assertThat(repository.list(Fixtures.uuid())).isEmpty();
        assertThat(repository.list("not-a-uuid")).isEmpty();
    }
}
