package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;

/**
 * Two PUTs of the same user at the same time, each in its own thread and transaction. The recording gateway holds
 * both after the sandbox accepted them, so they reach the database together. Real transactions, so the test is not
 * {@code @Transactional} and cleans up after itself.
 *
 * <p>The recording gateway gives this class a Spring context of its own; it is closed after the class so that its
 * connection pool does not stay open next to the cached contexts of the other integration tests.
 */
@SpringBootTest
@AutoConfigureMockMvc(print= MockMvcPrint.NONE)
@Import(RecordingPaymentGatewayConfiguration.class)
@DirtiesContext
class PaymentMethodConcurrencyIT {

    private static final String URL= "/api/user/payment-method";
    private static final String PASSWORD= "correct-horse";
    private static final List<String> BODIES= List.of(
            "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"expiryMonth\":12,\"expiryYear\":2030,\"cvc\":\"123\"}",
            "{\"type\":\"MB_WAY\",\"phoneNumber\":\"912345000\"}");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private RecordingPaymentGateway sandbox;

    private String accountId;
    private String email;

    @BeforeEach
    void setUp() {
        sandbox.reset();
        accountId= UUID.randomUUID().toString();
        email= "race-" + accountId + "@rider.test";
        accounts.add(new Account(accountId, "Emma", email, encoder.encode(PASSWORD), Role.USER, null,
                AccountStatus.ACTIVE));
    }

    @AfterEach
    void cleanUp() {
        sandbox.reset();
        jdbc.sql("DELETE FROM payment_method WHERE account_id = ?").param(UUID.fromString(accountId)).update();
        jdbc.sql("DELETE FROM account WHERE id = ?").param(UUID.fromString(accountId)).update();
    }

    private MockHttpSession logIn() throws Exception {
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private Callable<Integer> change(MockHttpSession session, String body) {
        return () -> mvc.perform(put(URL).session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void twoSimultaneousChangesOfOneUserAreAppliedOneAfterTheOther() throws Exception {
        var sessions= List.of(logIn(), logIn());
        sandbox.holdRegistrationsUntil(2);

        var statuses= new ArrayList<Integer>();
        try (var threads= Executors.newFixedThreadPool(2)) {
            var answers= new ArrayList<Future<Integer>>();
            for (var i= 0; i < 2; i++) {
                answers.add(threads.submit(change(sessions.get(i), BODIES.get(i))));
            }
            for (var answer : answers) {
                statuses.add(answer.get(30, TimeUnit.SECONDS));
            }
        }

        assertThat(statuses).as("both requests succeed, one after the other").containsExactly(200, 200);
        var active= jdbc.sql("SELECT gateway_reference FROM payment_method WHERE account_id = ? AND removed_at IS NULL")
                .param(UUID.fromString(accountId)).query(String.class).list();
        assertThat(active).as("active payment methods").hasSize(1);
        var stillInTheSandbox= new ArrayList<>(sandbox.registered());
        stillInTheSandbox.removeAll(sandbox.removed());
        assertThat(stillInTheSandbox).as("references left in the sandbox").containsExactlyElementsOf(active);
    }
}
