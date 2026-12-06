package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * The payment sandbox follows the outcome of the database transaction: a reference is removed from it only once the
 * transaction that stopped using it has committed, and a reference it accepted is removed again when the transaction
 * rolls back. Real transactions, so the test is not {@code @Transactional} and cleans up after itself.
 *
 * <p>The recording gateway gives this class a Spring context of its own; it is closed after the class so that its
 * connection pool does not stay open next to the cached contexts of the other integration tests.
 */
@SpringBootTest
@Import(RecordingPaymentGatewayConfiguration.class)
@DirtiesContext
@ExtendWith(OutputCaptureExtension.class)
class PaymentMethodTransactionIT {

    private static final CardDetails CARD= new CardDetails("4242424242424242", 12, 2030, "123");
    private static final MbWayDetails MB_WAY= new MbWayDetails("912345000");

    @Autowired
    private PaymentMethodService service;

    @Autowired
    private RecordingPaymentGateway sandbox;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private PlatformTransactionManager transactions;

    private TransactionTemplate transaction;
    private String accountId;
    private String email;

    @BeforeEach
    void setUp() {
        sandbox.reset();
        transaction= new TransactionTemplate(transactions);
        accountId= new Fixtures(jdbc).user();
        email= accountId + "@rider.test";
    }

    @AfterEach
    void cleanUp() {
        sandbox.reset();
        jdbc.sql("DELETE FROM payment_method WHERE account_id = ?").param(UUID.fromString(accountId)).update();
        jdbc.sql("DELETE FROM account WHERE id = ?").param(UUID.fromString(accountId)).update();
    }

    private Optional<String> activeReference() {
        return jdbc.sql("SELECT gateway_reference FROM payment_method WHERE account_id = ? AND removed_at IS NULL")
                .param(UUID.fromString(accountId)).query(String.class).optional();
    }

    private String registeredCard() {
        var reference= service.register(email, CARD).gatewayReference();
        sandbox.reset();
        return reference;
    }

    @Test
    void replacementRemovesTheOldReferenceFromTheSandboxOnlyOnceCommitted() {
        var old= registeredCard();

        var created= transaction.execute(status -> {
            var method= service.register(email, MB_WAY);
            assertThat(sandbox.removed()).as("removed from the sandbox before the commit").isEmpty();
            return method;
        });

        assertThat(sandbox.removed()).containsExactly(old);
        assertThat(activeReference()).contains(created.gatewayReference());
    }

    @Test
    void replacementRolledBackRemovesOnlyTheNewReferenceAndKeepsTheOldMethod() {
        var old= registeredCard();

        var created= transaction.execute(status -> {
            var method= service.register(email, MB_WAY);
            status.setRollbackOnly();
            return method;
        });

        assertThat(sandbox.removed()).containsExactly(created.gatewayReference());
        assertThat(activeReference()).contains(old);
    }

    @Test
    void removalRemovesTheReferenceFromTheSandboxOnlyOnceCommitted() {
        var old= registeredCard();

        transaction.executeWithoutResult(status -> {
            service.remove(email);
            assertThat(sandbox.removed()).as("removed from the sandbox before the commit").isEmpty();
        });

        assertThat(sandbox.removed()).containsExactly(old);
        assertThat(activeReference()).isEmpty();
    }

    @Test
    void removalRolledBackLeavesTheSandboxAlone() {
        var old= registeredCard();

        transaction.executeWithoutResult(status -> {
            service.remove(email);
            status.setRollbackOnly();
        });

        assertThat(sandbox.removed()).isEmpty();
        assertThat(activeReference()).contains(old);
    }

    @Test
    void sandboxFailureAfterCommitIsLoggedAndTheRemovalStillHolds(CapturedOutput output) {
        var old= registeredCard();
        sandbox.failRemovals();

        assertThatNoException().isThrownBy(() -> service.remove(email));

        assertThat(activeReference()).isEmpty();
        assertThat(output.getAll()).contains("could not remove " + old + " after commit");
    }

    @Test
    void sandboxFailureAfterRollbackIsLoggedAndNotThrown(CapturedOutput output) {
        registeredCard();
        sandbox.failRemovals();

        var created= transaction.execute(status -> {
            var method= service.register(email, MB_WAY);
            status.setRollbackOnly();
            return method;
        });

        assertThat(output.getAll()).contains("could not remove " + created.gatewayReference() + " after rollback");
    }
}
