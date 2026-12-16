package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

/** Steps for the client's revenue of US8.7: GET /api/client/revenue as the logged in client manager. */
public class ClientRevenueSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public ClientRevenueSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("a trip from {string} of {bigdecimal} € paid in {word}, with a commission of {bigdecimal} €")
    public void aPaidTrip(String hubAlias, BigDecimal amount, String month, BigDecimal commission) {
        var charge= tripCharge(hubAlias, amount, month, "PAID");
        scenario.fixtures().revenueShare(charge, scenario.hub(hubAlias).clientId(), middleOf(month),
                amount.toPlainString(), commission.toPlainString(), null);
    }

    @Given("a trip from {string} of {bigdecimal} € not paid in {word}")
    public void anUnpaidTrip(String hubAlias, BigDecimal amount, String month) {
        tripCharge(hubAlias, amount, month, "UNPAID");
    }

    @When("I ask for the revenue of {word}")
    public void iAskForTheRevenue(String month) throws Exception {
        scenario.lastResult(mvc.perform(get("/api/client/revenue").param("month", month).session(scenario.session()))
                .andReturn());
    }

    @Then("the total charged is {bigdecimal} €, the commission {bigdecimal} € and the net amount {bigdecimal} €")
    public void theTotals(BigDecimal total, BigDecimal commission, BigDecimal net) throws Exception {
        assertThat(amount("$.totalCharged")).isEqualByComparingTo(total);
        assertThat(amount("$.commission")).isEqualByComparingTo(commission);
        assertThat(amount("$.net")).isEqualByComparingTo(net);
    }

    @Then("{int} trip(s) of {bigdecimal} € is/are listed as not paid")
    public void listedAsNotPaid(int count, BigDecimal total) throws Exception {
        List<Map<String, Object>> unpaid= JsonPath.read(body(), "$.unpaid");
        assertThat(unpaid).hasSize(count);
        assertThat(amount("$.unpaidTotal")).isEqualByComparingTo(total);
    }

    private String tripCharge(String hubAlias, BigDecimal amount, String month, String status) {
        var hub= scenario.hub(hubAlias);
        var fixtures= scenario.fixtures();
        var rider= fixtures.user();
        var vehicle= fixtures.vehicle(hub.clientId(), hub.code(), "E_BIKE", "AVAILABLE");
        var at= middleOf(month);
        var trip= fixtures.endedTrip(vehicle, hub.code(), rider, at.minusSeconds(1200), at);
        return fixtures.tripCharge(rider, trip, at, amount.toPlainString(), status);
    }

    private static Instant middleOf(String month) {
        return Instant.parse(month + "-15T12:00:00Z");
    }

    private BigDecimal amount(String path) throws Exception {
        return new BigDecimal(JsonPath.read(body(), path).toString());
    }

    private String body() throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        return response.getContentAsString(StandardCharsets.UTF_8);
    }
}
