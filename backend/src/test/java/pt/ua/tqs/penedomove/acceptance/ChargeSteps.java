package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.test.web.servlet.MockMvc;

/** Steps for US4.3: GET /api/user/charges and POST /api/user/charges/{id}/pay as the logged in user. */
public class ChargeSteps {

    private static final String URL= "/api/user/charges";

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public ChargeSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    private String charges() throws Exception {
        return mvc.perform(get(URL).session(scenario.session())).andReturn().getResponse().getContentAsString();
    }

    @When("I pay what I owe")
    public void iPayWhatIOwe() throws Exception {
        String id= JsonPath.read(charges(), "$[0].id");
        scenario.lastResult(mvc.perform(post(URL + "/" + id + "/pay").with(csrf()).session(scenario.session()))
                .andReturn());
    }

    @Then("I have {int} charge to pay, of {bigdecimal} €")
    public void iHaveChargesToPay(int count, BigDecimal total) throws Exception {
        List<Number> amounts= JsonPath.read(charges(), "$[*].amount");
        assertThat(amounts).hasSize(count);
        assertThat(amounts.stream().map(amount -> new BigDecimal(amount.toString())).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(total);
    }

    @Then("I have no charge to pay")
    public void iHaveNoChargeToPay() throws Exception {
        List<Object> open= JsonPath.read(charges(), "$[*]");
        assertThat(open).isEmpty();
    }

    @Then("the payment is refused with the message {string}")
    public void thePaymentIsRefusedWithTheMessage(String message) throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isGreaterThanOrEqualTo(400);
        assertThat((String) JsonPath.read(response.getContentAsString(), "$.message")).isEqualTo(message);
    }
}
