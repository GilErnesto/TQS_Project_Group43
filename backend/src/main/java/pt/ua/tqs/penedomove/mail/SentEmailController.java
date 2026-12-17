package pt.ua.tqs.penedomove.mail;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: sent emails")
@RestController
@RequestMapping("/api/admin/sent-emails")
class SentEmailController {

    private final SimulatedEmailSender mailer;

    SentEmailController(SimulatedEmailSender mailer) {
        this.mailer= mailer;
    }

    @Operation(summary= "List the emails of the simulated sender, newest first, optionally of one recipient")
    @GetMapping
    List<SentEmailResponse> list(@RequestParam(required= false) String to) {
        var emails= new ArrayList<>(to == null ? mailer.sent() : mailer.sentTo(to));
        Collections.reverse(emails);
        return emails.stream().map(SentEmailResponse::of).toList();
    }
}
