package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/** Steps for the commission of US4.4, recorded when a charge is paid and reversed when it is refunded. */
public class CommissionSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;

    public CommissionSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
    }

    @Given("the client of {string} pays a commission of {int}%")
    public void theClientPaysACommissionOf(String hubAlias, int pct) {
        jdbc.sql("UPDATE client SET commission_pct = ? WHERE id = ?")
                .params(pct, UUID.fromString(scenario.hub(hubAlias).clientId()))
                .update();
    }

    @When("an administrator refunds my trip")
    public void anAdministratorRefundsMyTrip() throws Exception {
        var charge= jdbc.sql("SELECT id::text FROM charge WHERE account_id = ?").params(account())
                .query(String.class).single();
        var response= mvc.perform(post("/api/admin/charges/" + charge + "/refund").with(csrf())
                        .with(user("admin@acceptance.test").roles("ADMIN")))
                .andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Then("PenedoMove keeps {bigdecimal} € and the client of {string} gets {bigdecimal} €")
    public void theMoneyIsSplit(BigDecimal commission, String hubAlias, BigDecimal net) {
        var share= share();
        assertThat(share.get("client_id")).isEqualTo(UUID.fromString(scenario.hub(hubAlias).clientId()));
        assertThat((BigDecimal) share.get("commission_amount")).isEqualByComparingTo(commission);
        assertThat((BigDecimal) share.get("client_net")).isEqualByComparingTo(net);
        assertThat(share.get("reversed_at")).isNull();
    }

    @Then("no commission has been recorded")
    public void noCommissionHasBeenRecorded() {
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM revenue_share r JOIN charge c ON c.id = r.charge_id
                        WHERE c.account_id = ?""")
                .params(account()).query(Integer.class).single()).isZero();
    }

    @Then("the commission of my trip has been reversed")
    public void theCommissionHasBeenReversed() {
        assertThat(share().get("reversed_at")).isNotNull();
    }

    private Map<String, Object> share() {
        return jdbc.sql("""
                        SELECT r.* FROM revenue_share r JOIN charge c ON c.id = r.charge_id
                        WHERE c.account_id = ?""")
                .params(account()).query().singleRow();
    }

    private UUID account() {
        return UUID.fromString(scenario.accountId());
    }
}
