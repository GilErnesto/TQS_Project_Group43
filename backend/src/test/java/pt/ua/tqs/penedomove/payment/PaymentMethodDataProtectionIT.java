package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;

/**
 * AC3 of US4.1: card number, expiry, CVC and MB WAY number are never stored, returned or logged, whatever the
 * outcome of the request. Spring Web and the application log at DEBUG during each test, so that request bodies
 * written by the framework are checked too. MockMvc does not print failed requests, which would put the test
 * data itself into the captured output of the next tests.
 */
@SpringBootTest
@AutoConfigureMockMvc(print= MockMvcPrint.NONE)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class PaymentMethodDataProtectionIT {

    private static final String URL= "/api/user/payment-method";
    private static final String CARD= "4242424242424242";
    private static final String DECLINED_CARD= "4000000000000002";
    private static final String CVC= "7319";
    private static final String PHONE= "912345000";
    private static final String DECLINED_PHONE= "910000000";
    private static final List<String> VERBOSE_LOGGERS= List.of("org.springframework.web", "pt.ua.tqs.penedomove");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private JdbcClient jdbc;

    private final LoggingSystem logging= LoggingSystem.get(getClass().getClassLoader());
    private MockHttpSession session;
    private String accountId;

    @BeforeEach
    void logInWithVerboseLogs() throws Exception {
        VERBOSE_LOGGERS.forEach(logger -> logging.setLogLevel(logger, LogLevel.DEBUG));
        var email= "pay-" + UUID.randomUUID() + "@rider.test";
        accountId= UUID.randomUUID().toString();
        accounts.add(new Account(accountId, "Emma", email, encoder.encode("correct-horse"), Role.USER, null,
                AccountStatus.ACTIVE));
        var result= mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse\"}".formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        session= (MockHttpSession) result.getRequest().getSession(false);
    }

    @AfterEach
    void restoreLogLevels() {
        VERBOSE_LOGGERS.forEach(logger -> logging.setLogLevel(logger, null));
    }

    private static String card(String number) {
        return """
                {"type":"CARD","cardNumber":"%s","expiryMonth":12,"expiryYear":2030,"cvc":"%s"}"""
                .formatted(number, CVC);
    }

    private static String mbWay(String phone) {
        return "{\"type\":\"MB_WAY\",\"phoneNumber\":\"%s\"}".formatted(phone);
    }

    /** Puts the body and checks the status, and that the answer does not echo any of the secrets. */
    private void putExpecting(String json, ResultMatcher expectedStatus, String... secrets) throws Exception {
        var body= mvc.perform(put(URL).session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(expectedStatus)
                .andReturn().getResponse().getContentAsString();
        assertNoneAppearIn(body, "response", secrets);
    }

    /** Every column of the account's payment method rows, removed ones included, as text. */
    private String storedRows() {
        return String.join("\n", jdbc.sql("SELECT row_to_json(p)::text FROM payment_method p WHERE account_id = ?")
                .param(UUID.fromString(accountId)).query(String.class).list());
    }

    /** Looks for each secret as a whole token, so that a CVC inside a longer number or a UUID is not a match. */
    private static void assertNoneAppearIn(String text, String where, String... secrets) {
        for (var secret : secrets) {
            var token= Pattern.compile("(?<![0-9A-Za-z])" + secret + "(?![0-9A-Za-z])");
            assertThat(token.matcher(text).find()).as("a secret of length %d appears in the %s", secret.length(), where)
                    .isFalse();
        }
    }

    @Test
    void acceptedCardIsStoredAsReferenceAndLabelOnly(CapturedOutput output) throws Exception {
        putExpecting(card(CARD), status().isOk(), CARD, CVC);

        var stored= storedRows();
        assertThat(stored).contains("Visa •••• 4242").contains("sim_pm_");
        assertNoneAppearIn(stored, "database", CARD, CVC, "424242424242", "12/2030", "2030");
        assertNoneAppearIn(output.getAll(), "logs", CARD, CVC);
    }

    @Test
    void acceptedMbWayIsStoredAsReferenceAndLabelOnly(CapturedOutput output) throws Exception {
        putExpecting(mbWay(PHONE), status().isOk(), PHONE);

        var stored= storedRows();
        assertThat(stored).contains("MB WAY •••• 000");
        assertNoneAppearIn(stored, "database", PHONE, "912345");
        assertNoneAppearIn(output.getAll(), "logs", PHONE);
    }

    @Test
    void cardRefusedByTheSandboxLeavesNoTrace(CapturedOutput output) throws Exception {
        putExpecting(card(DECLINED_CARD), status().isUnprocessableContent(), DECLINED_CARD, CVC);

        assertThat(storedRows()).isEmpty();
        assertNoneAppearIn(output.getAll(), "logs", DECLINED_CARD, CVC);
    }

    @Test
    void mbWayRefusedByTheSandboxLeavesNoTrace(CapturedOutput output) throws Exception {
        putExpecting(mbWay(DECLINED_PHONE), status().isUnprocessableContent(), DECLINED_PHONE);

        assertThat(storedRows()).isEmpty();
        assertNoneAppearIn(output.getAll(), "logs", DECLINED_PHONE);
    }

    @Test
    void invalidCardLeavesNoTrace(CapturedOutput output) throws Exception {
        putExpecting("""
                {"type":"CARD","cardNumber":"%s","expiryMonth":13,"expiryYear":2030,"cvc":"%s"}"""
                .formatted(CARD, CVC), status().isBadRequest(), CARD, CVC);

        assertThat(storedRows()).isEmpty();
        assertNoneAppearIn(output.getAll(), "logs", CARD, CVC);
    }

    @ParameterizedTest
    @ValueSource(strings= {
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",,\"expiryMonth\":12,\"expiryYear\":2030,\"cvc\":\"7319\"}",
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"expiryMonth\":{\"n\":\"4242424242424242\"},\"expiryYear\":2030,\"cvc\":\"7319\"}",
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"expiryMonth\":12,\"expiryYear\":2030,\"cvc\":\"7319\"",
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"cvc\":\"7319\",\"expiryMonth\":12,\"expiryYear\":2030,}"
    })
    void malformedJsonIsABadRequestThatLeavesNoTrace(String json, CapturedOutput output) throws Exception {
        putExpecting(json, status().isBadRequest(), CARD, CVC);

        assertThat(storedRows()).isEmpty();
        assertThat(output.getAll()).as("the framework reported the parse error").contains("JSON parse error");
        assertNoneAppearIn(output.getAll(), "logs", CARD, CVC);
    }

    @ParameterizedTest
    @ValueSource(strings= {
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"expiryMonth\":\"4242424242424242\",\"expiryYear\":2030,\"cvc\":\"7319\"}",
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"expiryMonth\":\"12/2030\",\"expiryYear\":2030,\"cvc\":\"7319\"}",
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"expiryMonth\":12,\"expiryYear\":\"7319\",\"cvc\":\"x\"}",
        "{\"type\":\"CARD\",\"cardNumber\":\"4242424242424242\",\"expiryMonth\":\"doze\",\"expiryYear\":2030,\"cvc\":\"7319\"}"
    })
    void sensitiveValueTypedInTheWrongFieldIsNotEchoed(String json, CapturedOutput output) throws Exception {
        putExpecting(json, status().isBadRequest(), CARD, CVC, "12/2030");

        assertThat(storedRows()).isEmpty();
        assertNoneAppearIn(output.getAll(), "logs", CARD, CVC, "12/2030");
    }
}
