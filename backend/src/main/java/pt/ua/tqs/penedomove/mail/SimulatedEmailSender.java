package pt.ua.tqs.penedomove.mail;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SimulatedEmailSender implements EmailSender {

    private static final Logger LOG= LoggerFactory.getLogger(SimulatedEmailSender.class);
    private static final int CAPACITY= 200;

    private final Deque<Email> sent= new ArrayDeque<>();
    private long count;

    @Override
    public synchronized void send(Email email) {
        sent.addLast(email);
        if (sent.size() > CAPACITY) {
            sent.removeFirst();
        }
        count++;
        LOG.info("Simulated email subject={} count={}", email.subject(), count);
    }

    public synchronized List<Email> sent() {
        return List.copyOf(sent);
    }

    public synchronized List<Email> sentTo(String address) {
        return sent.stream().filter(email -> email.to().equals(address)).toList();
    }
}
