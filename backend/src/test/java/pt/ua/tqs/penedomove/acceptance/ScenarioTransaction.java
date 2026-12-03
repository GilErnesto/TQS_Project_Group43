package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

/**
 * Runs each scenario in a transaction that is always rolled back, so scenarios leave no data behind and do not
 * depend on each other. cucumber-spring ignores {@code @Transactional} on the context configuration class, so the
 * transaction is opened and closed here. MockMvc runs in the same thread, so the requests made by the steps join it.
 */
public class ScenarioTransaction {

    private final PlatformTransactionManager transactions;
    private TransactionStatus transaction;

    public ScenarioTransaction(PlatformTransactionManager transactions) {
        this.transactions= transactions;
    }

    @Before(order= 0)
    public void begin() {
        transaction= transactions.getTransaction(new DefaultTransactionDefinition());
        assertThat(transaction.isNewTransaction()).as("a fresh transaction for the scenario").isTrue();
    }

    @After(order= 0)
    public void rollBack() {
        if (transaction != null && !transaction.isCompleted()) {
            transactions.rollback(transaction);
        }
    }
}
