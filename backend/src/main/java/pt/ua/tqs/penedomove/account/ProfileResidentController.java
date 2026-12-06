package pt.ua.tqs.penedomove.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.tqs.penedomove.resident.ResidentRequest;
import pt.ua.tqs.penedomove.resident.ResidentService;

@Tag(name= "User: resident requests")
@RestController
@RequestMapping("/api/user/resident-requests")
class ProfileResidentController {

    private final ResidentService residents;
    private final AccountRepository accounts;

    ProfileResidentController(ResidentService residents, AccountRepository accounts) {
        this.residents= residents;
        this.accounts= accounts;
    }

    @Operation(summary= "Request resident status for a client")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ResidentRequest request(@Valid @RequestBody ResidentRequestCommand command, Authentication user) {
        return residents.request(accountId(user), command.clientId());
    }

    @Operation(summary= "List my resident requests")
    @GetMapping
    List<ResidentRequest> mine(Authentication user) {
        return residents.requestsOf(accountId(user));
    }

    private String accountId(Authentication user) {
        return accounts.findByEmail(user.getName())
                .map(Account::id)
                .orElseThrow(() -> new AccessDeniedException("Unknown account"));
    }
}
