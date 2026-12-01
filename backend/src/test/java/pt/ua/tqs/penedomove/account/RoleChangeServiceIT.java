package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class RoleChangeServiceIT {

    private static final Instant NOW= Instant.parse("2026-11-28T12:00:00Z");

    @Autowired
    private AccountRepository repository;

    @Autowired
    private RoleChangeRepository changes;

    private RoleChangeService service;
    private ListAppender<ILoggingEvent> logs;
    private Logger logger;
    private String emma;

    @BeforeEach
    void setUp() {
        service= new RoleChangeService(repository, changes, Clock.fixed(NOW, ZoneOffset.UTC));
        emma= Fixtures.uuid();
        repository.add(new Account(emma, "Emma", "rcs-emma@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE));
        repository.add(new Account(Fixtures.uuid(), "Other", "rcs-other-admin@example.com", "hash", Role.ADMIN, null,
                AccountStatus.ACTIVE));
        logger= (Logger) LoggerFactory.getLogger(RoleChangeService.class);
        logs= new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    private List<RoleChange> changesOf(String accountId) {
        return service.changes().stream().filter(change -> change.accountId().equals(accountId)).toList();
    }

    @Test
    void changingRoleUpdatesTheAccountAndKeepsTheOtherFields() {
        var updated= service.changeRole(emma, Role.TECHNICIAN, "admin");

        assertThat(updated).isEqualTo(
                new Account(emma, "Emma", "rcs-emma@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));
        assertThat(repository.findById(emma)).contains(updated);
    }

    @Test
    void changingRoleKeepsTheOrganisation() {
        var rui= Fixtures.uuid();
        repository.add(new Account(rui, "Rui", "rcs-rui@example.com", "hash", Role.USER, Fixtures.DEMO_CLIENT, AccountStatus.ACTIVE));

        assertThat(service.changeRole(rui, Role.CLIENT_MANAGER, "admin").clientId()).isEqualTo(Fixtures.DEMO_CLIENT);
    }

    @Test
    void clientManagerRoleNeedsAnOrganisation() {
        assertThatThrownBy(() -> service.changeRole(emma, Role.CLIENT_MANAGER, "admin"))
                .isInstanceOf(InvalidStaffAccountException.class);

        assertThat(repository.findById(emma).orElseThrow().role()).isEqualTo(Role.USER);
        assertThat(changesOf(emma)).isEmpty();
    }

    @Test
    void everyChangeIsRecordedWithAuthorAndTime() {
        service.changeRole(emma, Role.TECHNICIAN, "admin");
        service.changeRole(emma, Role.ADMIN, "rcs-other-admin@example.com");

        assertThat(changesOf(emma)).containsExactly(
                new RoleChange(emma, Role.USER, Role.TECHNICIAN, "admin", NOW),
                new RoleChange(emma, Role.TECHNICIAN, Role.ADMIN, "rcs-other-admin@example.com", NOW));
    }

    @Test
    void everyChangeIsAlsoLoggedWithAuthorAndTime() {
        service.changeRole(emma, Role.ADMIN, "admin");

        assertThat(logs.list).singleElement().satisfies(event ->
                assertThat(event.getFormattedMessage()).contains(emma, "USER", "ADMIN", "admin", NOW.toString()));
    }

    @Test
    void settingTheSameRoleChangesNothingAndRecordsNothing() {
        var unchanged= service.changeRole(emma, Role.USER, "admin");

        assertThat(unchanged.role()).isEqualTo(Role.USER);
        assertThat(changesOf(emma)).isEmpty();
        assertThat(logs.list).isEmpty();
    }

    @Test
    void unknownAccountFailsAndRecordsNothing() {
        assertThatThrownBy(() -> service.changeRole("nope", Role.ADMIN, "admin"))
                .isInstanceOf(AccountNotFoundException.class);
    }
}
