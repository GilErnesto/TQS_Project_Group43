package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class RoleChangeServiceTest {

    private static final Instant NOW= Instant.parse("2026-11-28T12:00:00Z");

    private InMemoryAccountRepository repository;
    private RoleChangeLog log;
    private RoleChangeService service;
    private ListAppender<ILoggingEvent> logs;
    private Logger logger;

    @BeforeEach
    void setUp() {
        repository= new InMemoryAccountRepository();
        log= new RoleChangeLog();
        service= new RoleChangeService(repository, log, Clock.fixed(NOW, ZoneOffset.UTC));
        repository.add(new Account("1", "Emma", "emma@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        logger= (Logger) LoggerFactory.getLogger(RoleChangeService.class);
        logs= new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    @Test
    void changingRoleUpdatesTheAccountAndKeepsTheOtherFields() {
        var updated= service.changeRole("1", Role.TECHNICIAN, "admin");

        assertThat(updated).isEqualTo(new Account("1", "Emma", "emma@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));
        assertThat(repository.findById("1")).contains(updated);
    }

    @Test
    void changingRoleKeepsTheOrganisation() {
        repository.add(new Account("2", "Rui", "rui@example.com", "hash", Role.USER, "A", AccountStatus.ACTIVE));

        assertThat(service.changeRole("2", Role.CLIENT_MANAGER, "admin").clientId()).isEqualTo("A");
    }

    @Test
    void everyChangeIsRecordedWithAuthorAndTime() {
        service.changeRole("1", Role.TECHNICIAN, "admin");
        service.changeRole("1", Role.CLIENT_MANAGER, "other-admin");

        assertThat(log.all()).containsExactly(
                new RoleChange("1", Role.USER, Role.TECHNICIAN, "admin", NOW),
                new RoleChange("1", Role.TECHNICIAN, Role.CLIENT_MANAGER, "other-admin", NOW));
    }

    @Test
    void everyChangeIsAlsoLoggedWithAuthorAndTime() {
        service.changeRole("1", Role.ADMIN, "admin");

        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getFormattedMessage()).contains("1", "USER", "ADMIN", "admin", NOW.toString());
        });
    }

    @Test
    void settingTheSameRoleChangesNothingAndRecordsNothing() {
        var unchanged= service.changeRole("1", Role.USER, "admin");

        assertThat(unchanged.role()).isEqualTo(Role.USER);
        assertThat(log.all()).isEmpty();
        assertThat(logs.list).isEmpty();
    }

    @Test
    void unknownAccountFailsAndRecordsNothing() {
        assertThatThrownBy(() -> service.changeRole("nope", Role.ADMIN, "admin"))
                .isInstanceOf(AccountNotFoundException.class);

        assertThat(log.all()).isEmpty();
    }
}
