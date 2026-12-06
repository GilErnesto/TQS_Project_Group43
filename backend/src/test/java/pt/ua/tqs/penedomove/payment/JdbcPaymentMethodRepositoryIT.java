package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcPaymentMethodRepositoryIT {

    private static final Instant CREATED= Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant REMOVED= Instant.parse("2026-12-02T10:00:00Z");

    @Autowired
    private PaymentMethodRepository methods;

    @Autowired
    private JdbcClient jdbc;

    private String account;

    @BeforeEach
    void setUp() {
        account= new Fixtures(jdbc).user();
    }

    private PaymentMethod method(String accountId, PaymentMethodType type, String label) {
        return new PaymentMethod(UUID.randomUUID().toString(), accountId, type, "sim_pm_" + UUID.randomUUID(), label,
                CREATED);
    }

    @Test
    void activeMethodIsReadBackAsStored() {
        var visa= method(account, PaymentMethodType.CARD, "Visa •••• 4242");

        methods.add(visa);

        assertThat(methods.active(account)).contains(visa);
    }

    @Test
    void accountWithoutMethodHasNoActiveOne() {
        methods.add(method(new Fixtures(jdbc).user(), PaymentMethodType.CARD, "Visa •••• 4242"));

        assertThat(methods.active(account)).isEmpty();
    }

    @Test
    void removedMethodIsKeptButNoLongerActive() {
        var visa= method(account, PaymentMethodType.CARD, "Visa •••• 4242");
        methods.add(visa);

        methods.markRemoved(visa.id(), REMOVED);

        assertThat(methods.active(account)).isEmpty();
        assertThat(jdbc.sql("SELECT removed_at FROM payment_method WHERE id = ?")
                .param(UUID.fromString(visa.id())).query(OffsetDateTime.class).single().toInstant())
                .isEqualTo(REMOVED);
    }

    @Test
    void newMethodCanBeAddedOnceTheOldOneIsRemoved() {
        var visa= method(account, PaymentMethodType.CARD, "Visa •••• 4242");
        var mbWay= method(account, PaymentMethodType.MB_WAY, "MB WAY •••• 000");
        methods.add(visa);
        methods.markRemoved(visa.id(), REMOVED);

        methods.add(mbWay);

        assertThat(methods.active(account)).contains(mbWay);
    }

    @Test
    void databaseRefusesTwoActiveMethodsForOneAccount() {
        methods.add(method(account, PaymentMethodType.CARD, "Visa •••• 4242"));

        assertThatThrownBy(() -> methods.add(method(account, PaymentMethodType.MB_WAY, "MB WAY •••• 000")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("payment_method_one_active_idx");
    }
}
