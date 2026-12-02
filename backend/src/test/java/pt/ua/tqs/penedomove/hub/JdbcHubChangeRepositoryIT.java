package pt.ua.tqs.penedomove.hub;

import static org.assertj.core.api.Assertions.assertThat;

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
class JdbcHubChangeRepositoryIT {

    private static final HubTerms OPENED= new HubTerms("Centro", new Location(40.6405, -8.6538), 4);
    private static final HubTerms ENLARGED= new HubTerms("Centro", new Location(40.6405, -8.6538), 8);

    @Autowired
    private HubChangeRepository changes;

    @Autowired
    private JdbcClient jdbc;

    private String client;

    @BeforeEach
    void setUp() {
        client= new Fixtures(jdbc).client("Hub Change Org");
    }

    private String hub() {
        return new Fixtures(jdbc).hub(client, 4);
    }

    @Test
    void keepsEveryChangeOfAHubNewestFirstWithItsTermsAndAuthor() {
        var hub= hub();
        var created= new HubChange(hub, HubChangeAction.CREATED, null, OPENED, "admin", Instant.parse("2026-12-01T09:00:00Z"));
        var updated= new HubChange(hub, HubChangeAction.UPDATED, OPENED, ENLARGED, "admin", Instant.parse("2026-12-01T10:00:00Z"));
        var removed= new HubChange(hub, HubChangeAction.REMOVED, ENLARGED, null, "admin", Instant.parse("2026-12-01T11:00:00Z"));

        changes.add(created);
        changes.add(updated);
        changes.add(removed);

        assertThat(changes.list(hub)).containsExactly(removed, updated, created);
    }

    @Test
    void listsOnlyTheChosenHubOrEveryHubWhenNoneIsChosen() {
        var first= hub();
        var second= hub();
        var ofFirst= new HubChange(first, HubChangeAction.CREATED, null, OPENED, "admin", Instant.parse("2026-12-01T09:00:00Z"));
        var ofSecond= new HubChange(second, HubChangeAction.CREATED, null, ENLARGED, "admin", Instant.parse("2026-12-01T09:30:00Z"));
        changes.add(ofFirst);
        changes.add(ofSecond);

        assertThat(changes.list(first)).containsExactly(ofFirst);
        assertThat(changes.list(null)).containsSubsequence(ofSecond, ofFirst);
        assertThat(changes.list("NO-HUB")).isEmpty();
    }
}
