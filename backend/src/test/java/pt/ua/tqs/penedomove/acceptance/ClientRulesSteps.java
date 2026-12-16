package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.client.ClientRules;
import pt.ua.tqs.penedomove.client.ClientRulesRequest;
import pt.ua.tqs.penedomove.client.ClientRulesService;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Steps for the client rules of US8.6: GET and PUT /api/client/rules as the logged in client manager. A change made
 * while a user is logged in goes through {@link ClientRulesService}, as the client's manager, so the user keeps the
 * session.
 */
public class ClientRulesSteps {

    private static final String PASSWORD= "correct-horse";

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final ClientRulesService rules;

    public ClientRulesSteps(ScenarioContext scenario, MockMvc mvc, AccountRepository accounts, PasswordEncoder encoder,
            ClientRulesService rules) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.accounts= accounts;
        this.encoder= encoder;
        this.rules= rules;
    }

    @Given("I am logged in as the manager of the client of {string}")
    public void iAmLoggedInAsTheManagerOf(String hubAlias) throws Exception {
        var email= "manager-" + UUID.randomUUID() + "@acceptance.test";
        var accountId= UUID.randomUUID().toString();
        accounts.add(new Account(accountId, "Acceptance manager", email, encoder.encode(PASSWORD), Role.CLIENT_MANAGER,
                scenario.hub(hubAlias).clientId(), AccountStatus.ACTIVE));
        scenario.accountId(accountId);
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        scenario.session((MockHttpSession) result.getRequest().getSession(false));
    }

    @When("I set the rules to {int} minutes at most, {bigdecimal} € per extra minute, a {bigdecimal} € no-show fee and {vehicleType}s for {userProfile}s at {bigdecimal} € per minute")
    public void iSetTheRules(int max, BigDecimal overtime, BigDecimal noShow, VehicleType type, UserProfile profile,
            BigDecimal price) throws Exception {
        var body= """
                {"maxDurationMinutes":%d,"overtimeRatePerMinute":%s,"noShowFee":%s,
                 "rates":[{"vehicleType":"%s","userProfile":"%s","pricePerMinute":%s}]}"""
                .formatted(max, overtime.toPlainString(), noShow.toPlainString(), type, profile, price.toPlainString());
        scenario.lastResult(mvc.perform(put("/api/client/rules").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn());
    }

    @Then("my organisation's rules are {int} minutes at most, {bigdecimal} € per extra minute and a {bigdecimal} € no-show fee")
    public void myRulesAre(int max, BigDecimal overtime, BigDecimal noShow) throws Exception {
        var body= currentRules();
        assertThat((Integer) JsonPath.read(body, "$.maxDurationMinutes")).isEqualTo(max);
        assertThat(new BigDecimal(JsonPath.read(body, "$.overtimeRatePerMinute").toString())).isEqualByComparingTo(overtime);
        assertThat(new BigDecimal(JsonPath.read(body, "$.noShowFee").toString())).isEqualByComparingTo(noShow);
    }

    @Then("only {userProfile}s may use {vehicleType}s, at {bigdecimal} € per minute")
    public void onlyMayUse(UserProfile profile, VehicleType type, BigDecimal price) throws Exception {
        List<Map<String, Object>> rates= JsonPath.read(currentRules(), "$.rates");
        assertThat(rates).singleElement().satisfies(rate -> {
            assertThat(rate).containsEntry("vehicleType", type.name()).containsEntry("userProfile", profile.name());
            assertThat(new BigDecimal(rate.get("pricePerMinute").toString())).isEqualByComparingTo(price);
        });
    }

    @Then("the rules are refused with the message {string}")
    public void theRulesAreRefusedWith(String message) throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat((String) JsonPath.read(response.getContentAsString(StandardCharsets.UTF_8), "$.message"))
                .isEqualTo(message);
    }

    @Given("the client of {string} has changed the price of {vehicleType}s for {userProfile}s to {bigdecimal} € per minute")
    public void theClientHasChangedThePrice(String hubAlias, VehicleType type, UserProfile profile, BigDecimal price) {
        var manager= scenario.fixtures().manager(scenario.hub(hubAlias).clientId());
        var current= rules.rules(manager);
        var rates= new ArrayList<ClientRules.Rate>();
        for (var rate : current.rates()) {
            var changed= rate.vehicleType() == type && rate.userProfile() == profile;
            rates.add(changed ? new ClientRules.Rate(type, profile, price) : rate);
        }
        rules.replace(manager, new ClientRulesRequest(current.maxDurationMinutes(),
                current.overtimeRatePerMinute(), current.noShowFee(), rates));
    }

    private String currentRules() throws Exception {
        var response= mvc.perform(get("/api/client/rules").session(scenario.session())).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        return response.getContentAsString(StandardCharsets.UTF_8);
    }
}
