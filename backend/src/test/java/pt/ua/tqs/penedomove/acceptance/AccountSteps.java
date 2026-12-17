package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.mail.SimulatedEmailSender;

public class AccountSteps {

    private static final String PASSWORD= "correct-horse";
    private static final Pattern TOKEN= Pattern.compile("token=([A-Za-z0-9_-]+)");

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final SimulatedEmailSender mail;
    private final Environment environment;
    private final Map<String, String> clients= new HashMap<>();
    private boolean anonymous;
    private String myEmail;
    private int mailsBefore;

    public AccountSteps(ScenarioContext scenario, MockMvc mvc, JdbcClient jdbc, AccountRepository accounts,
            PasswordEncoder encoder, SimulatedEmailSender mail, Environment environment) {
        this.scenario= scenario;
        this.mvc= mvc;
        this.jdbc= jdbc;
        this.accounts= accounts;
        this.encoder= encoder;
        this.mail= mail;
        this.environment= environment;
    }

    @ParameterType("user|client manager|technician|admin")
    public String area(String name) {
        return switch (name) {
            case "user" -> "/api/user/notifications";
            case "client manager" -> "/api/client/hubs";
            case "technician" -> "/api/technician/alerts";
            default -> "/api/admin/clients";
        };
    }

    @Given("I am not logged in")
    public void iAmNotLoggedIn() {
        anonymous= true;
    }

    @Given("I log in with the role {string}")
    public void iLogInWithTheRole(String role) throws Exception {
        var email= role.replace(' ', '-') + "-" + UUID.randomUUID() + "@acceptance.test";
        var id= UUID.randomUUID().toString();
        var kind= Role.valueOf(role.toUpperCase(Locale.ROOT).replace(' ', '_'));
        var clientId= kind == Role.CLIENT_MANAGER ? scenario.client() : null;
        accounts.add(new Account(id, "Acceptance " + role, email, encoder.encode(PASSWORD), kind, clientId,
                AccountStatus.ACTIVE));
        scenario.accountId(id);
        logIn(email, PASSWORD);
    }

    @Given("I am logged in with the email {string} and the password {string}")
    public void iAmLoggedInWith(String email, String password) throws Exception {
        scenario.accountId(JsonPath.read(body(logIn(email, password)), "$.id"));
    }

    @Given("I register with the name {string}, the email {string} and the password {string} accepting the terms")
    public void iRegisterAcceptingTheTerms(String name, String email, String password) throws Exception {
        register(name, email, password, true);
    }

    @When("I register with the name {string}, the email {string} and the password {string} without accepting the terms")
    public void iRegisterWithoutAcceptingTheTerms(String name, String email, String password) throws Exception {
        register(name, email, password, false);
    }

    @Given("an account with the email {string} exists")
    public void anAccountWithTheEmailExists(String email) {
        insertAccount(email, "USER");
    }

    @Given("an account {string} with the role {word} exists")
    public void anAccountWithTheRoleExists(String email, String role) {
        insertAccount(email, role);
    }

    @Given("the client {string} exists")
    public void theClientExists(String name) {
        clients.put(name, scenario.fixtures().client(name));
    }

    @When("I open the {area} area")
    public void iOpenTheArea(String path) throws Exception {
        MockHttpServletRequestBuilder request= get(path);
        if (!anonymous) {
            request.session(scenario.session());
        }
        scenario.lastResult(mvc.perform(request).andReturn());
    }

    @When("I change the role of {string} to {word}")
    public void iChangeTheRole(String email, String role) throws Exception {
        scenario.lastResult(mvc.perform(put("/api/admin/accounts/%s/role".formatted(idOf(email))).with(csrf())
                        .session(scenario.session()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"%s\"}".formatted(role)))
                .andReturn());
    }

    @When("I change my own role to {word}")
    public void iChangeMyOwnRole(String role) throws Exception {
        iChangeTheRole(myEmail, role);
    }

    @Then("my role is still {word}")
    public void myRoleIsStill(String role) {
        theAccountHasTheRole(myEmail, role);
    }

    @When("I create a client manager account for {string} linked to the client {string}")
    public void iCreateAManager(String email, String clientName) throws Exception {
        createStaff(email, "CLIENT_MANAGER", "\"" + clientId(clientName) + "\"");
    }

    @When("I create a client manager account for {string} without a client")
    public void iCreateAManagerWithoutAClient(String email) throws Exception {
        createStaff(email, "CLIENT_MANAGER", "null");
    }

    @When("I create a technician account for {string}")
    public void iCreateATechnician(String email) throws Exception {
        createStaff(email, "TECHNICIAN", "null");
    }

    @When("I create a technician account for {string} linked to the client {string}")
    public void iCreateATechnicianWithAClient(String email, String clientName) throws Exception {
        createStaff(email, "TECHNICIAN", "\"" + clientId(clientName) + "\"");
    }

    @When("{string} sets the password {string} with the emailed link")
    public void setsThePassword(String email, String password) throws Exception {
        var sent= mail.sentTo(email);
        assertThat(sent).as("emails sent to %s", email).isNotEmpty();
        var matcher= TOKEN.matcher(sent.getLast().body());
        assertThat(matcher.find()).as("a link with a token in the email").isTrue();
        scenario.lastResult(mvc.perform(post("/api/auth/password-setup").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"password\":\"%s\"}".formatted(matcher.group(1), password)))
                .andReturn());
    }

    @When("I deactivate the account {string}")
    public void iDeactivateTheAccount(String email) throws Exception {
        deactivate(idOf(email));
    }

    @When("I deactivate my own account")
    public void iDeactivateMyOwnAccount() throws Exception {
        deactivate(scenario.accountId());
    }

    @Then("my account is created with the role {word}")
    public void myAccountIsCreated(String role) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(HttpStatus.CREATED.value());
        assertThat((String) JsonPath.read(body(result), "$.role")).isEqualTo(role);
    }

    @Then("{string} can log in with the password {string}")
    public void canLogIn(String email, String password) throws Exception {
        assertThat(postLogin(email, password).getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Then("{string} cannot log in with the password {string}")
    public void cannotLogIn(String email, String password) throws Exception {
        var result= postLogin(email, password);
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo("Invalid email or password");
    }

    @Then("no account exists for {string}")
    public void noAccountExists(String email) {
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE email = ?").params(email.toLowerCase(Locale.ROOT))
                .query(Long.class).single()).isZero();
    }

    @Then("the request is refused with status {int} and the message {string}")
    public void theRequestIsRefused(int status, String message) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(status);
        assertThat((String) JsonPath.read(body(result), "$.message")).isEqualTo(message);
    }

    @Then("the request is refused with status {int} and a message containing {string}")
    public void theRequestIsRefusedWithPart(int status, String part) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(status);
        assertThat((String) JsonPath.read(body(result), "$.message")).contains(part);
    }

    @Then("the access is allowed")
    public void theAccessIsAllowed() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Then("the access is refused with status {int}")
    public void theAccessIsRefused(int status) throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(status);
        assertThat(body(result)).as("no data in a refused answer").isEmpty();
    }

    @Then("sessions expire after {int} days of inactivity")
    public void sessionsExpire(int days) {
        var timeout= environment.getProperty("server.servlet.session.timeout", Duration.class);
        assertThat(timeout).isEqualTo(Duration.ofDays(days));
    }

    @Then("the account {string} has the role {word}")
    public void theAccountHasTheRole(String email, String role) {
        assertThat(jdbc.sql("SELECT role FROM account WHERE email = ?").params(email).query(String.class).single())
                .isEqualTo(role);
    }

    @Then("the change of {string} from {word} to {word} is logged with my name as author and the time of the change")
    public void theChangeIsLogged(String email, String from, String to) throws Exception {
        var result= mvc.perform(get("/api/admin/role-changes").session(scenario.session())).andReturn();
        List<Map<String, Object>> changes= JsonPath.read(body(result),
                "$[?(@.accountId == '%s')]".formatted(idOf(email)));
        assertThat(changes).hasSize(1);
        var change= changes.getFirst();
        assertThat(change).containsEntry("from", from).containsEntry("to", to).containsEntry("author", myEmail);
        assertThat(Duration.between(Instant.parse((String) change.get("at")), Instant.now()).abs())
                .isLessThan(Duration.ofMinutes(1));
    }

    @Then("the account is created and the response shows no password")
    public void theAccountIsCreated() throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(HttpStatus.CREATED.value());
        Map<String, Object> account= JsonPath.read(body(result), "$");
        assertThat(account.keySet()).noneMatch(key -> key.toLowerCase(Locale.ROOT).contains("password"));
    }

    @Then("an email to set the password is sent to {string}")
    public void anEmailIsSent(String address) {
        assertThat(mail.sent()).hasSize(mailsBefore + 1);
        var email= mail.sent().getLast();
        assertThat(email.to()).isEqualTo(address);
        assertThat(email.subject()).isEqualTo("Set your PenedoMove password");
        assertThat(email.body()).contains("/set-password?token=");
    }

    @Then("the account {string} is linked to the client {string}")
    public void theAccountIsLinkedToTheClient(String email, String clientName) {
        assertThat(clientOf(email)).isEqualTo(clientId(clientName));
    }

    @Then("the account {string} is linked to no client")
    public void theAccountIsLinkedToNoClient(String email) {
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE email = ? AND client_id IS NOT NULL").params(email)
                .query(Long.class).single()).isZero();
    }

    @Then("the password is set")
    public void thePasswordIsSet() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.NO_CONTENT.value());
    }

    private MvcResult logIn(String email, String password) throws Exception {
        var result= postLogin(email, password);
        assertThat(result.getResponse().getStatus()).as("logging in as " + email).isEqualTo(HttpStatus.OK.value());
        scenario.session((MockHttpSession) result.getRequest().getSession(false));
        anonymous= false;
        myEmail= email;
        return result;
    }

    private MvcResult postLogin(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andReturn();
    }

    private void register(String name, String email, String password, boolean terms) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"acceptedTerms\":%s}"
                                .formatted(name, email, password, terms)))
                .andReturn());
    }

    private void createStaff(String email, String role, String clientJson) throws Exception {
        mailsBefore= mail.sent().size();
        scenario.lastResult(mvc.perform(post("/api/admin/accounts").with(csrf()).session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Staff %s\",\"email\":\"%s\",\"role\":\"%s\",\"clientId\":%s}"
                                .formatted(email, email, role, clientJson)))
                .andReturn());
    }

    private void deactivate(String accountId) throws Exception {
        scenario.lastResult(mvc.perform(post("/api/admin/accounts/%s/deactivate".formatted(accountId)).with(csrf())
                        .session(scenario.session()))
                .andReturn());
    }

    private void insertAccount(String email, String role) {
        jdbc.sql("""
                        INSERT INTO account (id, name, email, password_hash, role, status)
                        VALUES (?, 'Acceptance account', ?, 'hash', ?, 'ACTIVE')""")
                .params(UUID.randomUUID(), email, role)
                .update();
    }

    private String idOf(String email) {
        return jdbc.sql("SELECT CAST(id AS text) FROM account WHERE email = ?").params(email.toLowerCase(Locale.ROOT))
                .query(String.class).single();
    }

    private String clientOf(String email) {
        return jdbc.sql("SELECT CAST(client_id AS text) FROM account WHERE email = ?").params(email)
                .query(String.class).single();
    }

    private String clientId(String name) {
        return clientNamed(name);
    }

    String clientNamed(String name) {
        assertThat(clients).as("a client declared in a Given step").containsKey(name);
        return clients.get(name);
    }

    void rememberClient(String name, String id) {
        clients.put(name, id);
    }

    String myEmail() {
        return myEmail;
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
