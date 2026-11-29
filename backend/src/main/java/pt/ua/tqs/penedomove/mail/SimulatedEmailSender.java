package pt.ua.tqs.penedomove.mail;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SimulatedEmailSender implements EmailSender {

    private static final Logger LOG= LoggerFactory.getLogger(SimulatedEmailSender.class);

    private final List<Email> sent= new CopyOnWriteArrayList<>();

    @Override
    public void send(Email email) {
        sent.add(email);
        LOG.info("Simulated email to={} subject={} body={}", email.to(), email.subject(), email.body());
    }

    public List<Email> sent() {
        return List.copyOf(sent);
    }

    public List<Email> sentTo(String address) {
        return sent.stream().filter(email -> email.to().equals(address)).toList();
    }
}
