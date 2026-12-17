package pt.ua.tqs.penedomove.mail;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class SimulatedEmailSenderTest {

    private final SimulatedEmailSender sender= new SimulatedEmailSender();
    private ListAppender<ILoggingEvent> logs;
    private Logger logger;

    @BeforeEach
    void setUp() {
        logger= (Logger) LoggerFactory.getLogger(SimulatedEmailSender.class);
        logs= new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(logs);
    }

    @Test
    void sentEmailsAreKeptInOrderAndFilteredByRecipient() {
        // Testa: que os emails enviados ficam guardados por ordem e se filtram pelo destinatário.
        // Como: envia dois emails para destinatários diferentes e consulta sent(), sentTo() e um destinatário sem envios.
        // Espera: sent() devolve os dois por ordem, sentTo("b@example.com") só o segundo e o destinatário vazio nada.
        var first= new Email("a@example.com", "Hello", "Body A");
        var second= new Email("b@example.com", "Hi", "Body B");

        sender.send(first);
        sender.send(second);

        assertThat(sender.sent()).containsExactly(first, second);
        assertThat(sender.sentTo("b@example.com")).containsExactly(second);
        assertThat(sender.sentTo("none@example.com")).isEmpty();
    }

    @Test
    void onlyTheNewestTwoHundredEmailsAreKept() {
        // Testa: que a lista de emails simulados fica limitada aos 200 mais recentes.
        // Como: envia 201 emails para endereços numerados e consulta sent().
        // Espera: 200 emails, sem o primeiro, começando no segundo e terminando no 201.
        for (var i= 1; i <= 201; i++) {
            sender.send(new Email("user" + i + "@example.com", "Subject " + i, "Body " + i));
        }

        assertThat(sender.sent()).hasSize(200);
        assertThat(sender.sent().getFirst().to()).isEqualTo("user2@example.com");
        assertThat(sender.sent().getLast().to()).isEqualTo("user201@example.com");
        assertThat(sender.sentTo("user1@example.com")).isEmpty();
    }

    @Test
    void sendingLogsOnlyTheSubjectAndACountNotTheBodyOrAddress() {
        // Testa: que o log do envio mostra o assunto e a contagem, sem o corpo (token do link) nem o destinatário.
        // Como: envia um email com assunto "Set your password" e corpo com token=abc; capta os eventos com ListAppender.
        // Espera: existe exatamente um evento com "Set your password" e "1", sem "token=abc" nem "a@example.com".
        sender.send(new Email("a@example.com", "Set your password", "Open https://app.test/set-password?token=abc"));

        assertThat(logs.list).singleElement().satisfies(event ->
                assertThat(event.getFormattedMessage())
                        .contains("Set your password", "1")
                        .doesNotContain("token=abc", "a@example.com"));
    }
}
