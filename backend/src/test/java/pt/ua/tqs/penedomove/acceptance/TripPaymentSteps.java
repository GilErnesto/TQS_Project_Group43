package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import pt.ua.tqs.penedomove.payment.ChargePaymentService;

/**
 * Steps for paying trips and no-show fees (US4.2) with the simulated payment sandbox.
 *
 * <p>Each scenario runs in a transaction that is rolled back ({@link ScenarioTransaction}), so the listener that sends
 * a charge after its transaction commits never runs here. The scenarios send the charges as the scheduler does,
 * through {@link ChargePaymentService#collectPending()}: its transactions join the scenario's, so it sees the
 * scenario's data. The listener itself is covered by the integration tests. Time passing is simulated by moving the
 * end of the payment window back.
 */
public class TripPaymentSteps {

    private final ScenarioContext scenario;
    private final JdbcClient jdbc;
    private final ChargePaymentService payments;

    public TripPaymentSteps(ScenarioContext scenario, JdbcClient jdbc, ChargePaymentService payments) {
        this.scenario= scenario;
        this.jdbc= jdbc;
        this.payments= payments;
    }

    @When("the payment sandbox collects the pending charges")
    public void theSandboxCollectsThePendingCharges() {
        payments.collectPending();
    }

    @When("the {int} minutes to pay have passed")
    public void theMinutesToPayHavePassed(int minutes) {
        // by the application's clock, which the payment window is checked against
        jdbc.sql("""
                UPDATE charge SET created_at = ?, due_at = ?
                WHERE account_id = ? AND status = 'PENDING'""")
                .params(Timestamp.from(Instant.now().minusSeconds(minutes * 60L)), Timestamp.from(Instant.now()),
                        account())
                .update();
        payments.expireOverdue();
    }

    @Then("nothing has been charged to my payment method")
    public void nothingHasBeenCharged() {
        assertThat(jdbc.sql("SELECT count(*) FROM charge WHERE account_id = ?").params(account())
                .query(Integer.class).single()).as("charges").isZero();
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM payment_attempt a JOIN payment_method m ON m.id = a.payment_method_id
                        WHERE m.account_id = ?""")
                .params(account()).query(Integer.class).single()).as("payment attempts").isZero();
    }

    @Then("my trip has been paid with my payment method: {bigdecimal} €")
    public void myTripHasBeenPaid(BigDecimal amount) {
        assertCharge("TRIP", "PAID", amount, List.of("SUCCEEDED"));
    }

    @Then("my no-show fee has been paid with my payment method: {bigdecimal} €")
    public void myNoShowFeeHasBeenPaid(BigDecimal amount) {
        assertCharge("NO_SHOW", "PAID", amount, List.of("SUCCEEDED"));
    }

    @Then("the payment of my trip was refused and {bigdecimal} € is still to pay")
    public void thePaymentOfMyTripWasRefused(BigDecimal amount) {
        assertCharge("TRIP", "PENDING", amount, List.of("REFUSED"));
    }

    @Then("my trip is recorded as unpaid: {bigdecimal} €")
    public void myTripIsRecordedAsUnpaid(BigDecimal amount) {
        assertCharge("TRIP", "UNPAID", amount, List.of("REFUSED"));
    }

    @Then("my receipt shows {int} minutes at {bigdecimal} € per minute, {int} of them overtime at {bigdecimal} € per minute, and {bigdecimal} € to pay")
    public void myReceiptShows(int minutes, BigDecimal tariff, int overtime, BigDecimal overtimeRate, BigDecimal total)
            throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        var body= response.getContentAsString(StandardCharsets.UTF_8);
        assertThat((Integer) JsonPath.read(body, "$.billedMinutes")).isEqualTo(minutes);
        assertThat(decimal(body, "$.pricePerMinute")).isEqualByComparingTo(tariff);
        assertThat((Integer) JsonPath.read(body, "$.overtimeMinutes")).isEqualTo(overtime);
        assertThat(decimal(body, "$.overtimeRatePerMinute")).isEqualByComparingTo(overtimeRate);
        assertThat(decimal(body, "$.finalAmount")).isEqualByComparingTo(total);
    }

    private void assertCharge(String kind, String status, BigDecimal amount, List<String> attempts) {
        var charge= jdbc.sql("SELECT id, status, amount FROM charge WHERE account_id = ? AND kind = ?")
                .params(account(), kind)
                .query((rs, row) -> new Object[] {rs.getObject("id"), rs.getString("status"), rs.getBigDecimal("amount")})
                .single();
        assertThat(charge[1]).as("status of the charge").isEqualTo(status);
        assertThat((BigDecimal) charge[2]).as("amount").isEqualByComparingTo(amount);
        assertThat(jdbc.sql("SELECT status FROM payment_attempt WHERE charge_id = ? ORDER BY created_at")
                .params(charge[0]).query(String.class).list()).as("payment attempts").isEqualTo(attempts);
    }

    private UUID account() {
        return UUID.fromString(scenario.accountId());
    }

    private static BigDecimal decimal(String body, String path) {
        return new BigDecimal(JsonPath.read(body, path).toString());
    }
}
