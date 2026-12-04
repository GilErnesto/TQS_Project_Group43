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
    void sendingWritesTheRecipientSubjectAndBodyToTheLog() {
        // Testa: que o envio escreve no log o destinatário, o assunto e o link existente no corpo do email.
        // Como: envia um email com assunto "Set your password" e link com token=abc; capta os eventos com ListAppender.
        // Espera: existe exatamente um evento e a mensagem formatada contém o email, o assunto e "token=abc".
        sender.send(new Email("a@example.com", "Set your password", "Open https://app.test/set-password?token=abc"));

        assertThat(logs.list).singleElement().satisfies(event ->
                assertThat(event.getFormattedMessage())
                        .contains("a@example.com", "Set your password", "token=abc"));
    }
}
