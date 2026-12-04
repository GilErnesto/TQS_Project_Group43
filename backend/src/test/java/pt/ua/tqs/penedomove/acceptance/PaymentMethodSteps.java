package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.payment.SimulatedPaymentGateway;

/**
 * Steps for /api/user/payment-method with the simulated payment sandbox. Cards always get an expiry date in the
 * future and a valid CVC, so that the scenarios only depend on the card number.
 */
public class PaymentMethodSteps {

    private static final String URL= "/api/user/payment-method";

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final SimulatedPaymentGateway sandbox;
    private String previousReference;

    public PaymentMethodSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, SimulatedPaymentGateway sandbox) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.sandbox= sandbox;
    }

    @Given("I have registered the card {string}")
    public void iHaveRegisteredTheCard(String number) throws Exception {
        iRegisterTheCard(number);
        assertAccepted();
        previousReference= activeReference();
    }

    @Given("I have registered MB WAY with the number {string}")
    public void iHaveRegisteredMbWay(String phone) throws Exception {
        iRegisterMbWay(phone);
        assertAccepted();
        previousReference= activeReference();
    }

    @When("I register the card {string}")
    public void iRegisterTheCard(String number) throws Exception {
        register("""
                {"type":"CARD","cardNumber":"%s","expiryMonth":12,"expiryYear":%d,"cvc":"123"}"""
                .formatted(number, Year.now().getValue() + 1));
    }

    @When("I register MB WAY with the number {string}")
    public void iRegisterMbWay(String phone) throws Exception {
        register("{\"type\":\"MB_WAY\",\"phoneNumber\":\"%s\"}".formatted(phone));
    }

    @When("I remove my payment method")
    public void iRemoveMyPaymentMethod() throws Exception {
        var result= mvc.perform(delete(URL).session(scenario.session()).with(csrf())).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
    }

    @Then("my payment method is a card labelled {string}")
    public void myPaymentMethodIsACardLabelled(String label) throws Exception {
        assertCurrent("CARD", label);
    }

    @Then("my payment method is MB WAY labelled {string}")
    public void myPaymentMethodIsMbWayLabelled(String label) throws Exception {
        assertCurrent("MB_WAY", label);
    }

    @Then("I have no payment method")
    public void iHaveNoPaymentMethod() throws Exception {
        assertThat(current().getResponse().getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    @Then("I have only one active payment method")
    public void iHaveOnlyOneActivePaymentMethod() {
        assertThat(jdbc.sql("SELECT count(*) FROM payment_method WHERE account_id = ? AND removed_at IS NULL")
                .param(UUID.fromString(scenario.accountId())).query(Long.class).single()).isEqualTo(1L);
    }

    @Then("my previous payment method was removed from the payment sandbox")
    public void myPreviousPaymentMethodWasRemovedFromTheSandbox() {
        assertThat(previousReference).as("a payment method registered in a Given step").isNotNull();
        assertThat(sandbox.isRegistered(previousReference)).isFalse();
        assertThat(sandbox.isRegistered(activeReference())).isTrue();
    }

    @Then("the payment method is refused with the message {string}")
    public void thePaymentMethodIsRefusedWithTheMessage(String message) throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT.value());
        assertThat((String) JsonPath.read(response.getContentAsString(StandardCharsets.UTF_8), "$.message"))
                .isEqualTo(message);
    }

    @Then("my payment method does not show the number {string}")
    public void myPaymentMethodDoesNotShowTheNumber(String number) throws Exception {
        assertThat(current().getResponse().getContentAsString(StandardCharsets.UTF_8)).doesNotContain(number);
        assertThat(scenario.lastResult().getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain(number);
    }

    private void register(String json) throws Exception {
        scenario.lastResult(mvc.perform(put(URL).session(scenario.session()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json)).andReturn());
    }

    private void assertAccepted() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    private MvcResult current() throws Exception {
        return mvc.perform(get(URL).session(scenario.session())).andReturn();
    }

    private void assertCurrent(String type, String label) throws Exception {
        var response= current().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        var body= response.getContentAsString(StandardCharsets.UTF_8);
        assertThat((String) JsonPath.read(body, "$.type")).isEqualTo(type);
        assertThat((String) JsonPath.read(body, "$.label")).isEqualTo(label);
    }

    private String activeReference() {
        return jdbc.sql("SELECT gateway_reference FROM payment_method WHERE account_id = ? AND removed_at IS NULL")
                .param(UUID.fromString(scenario.accountId())).query(String.class).single();
    }
}
