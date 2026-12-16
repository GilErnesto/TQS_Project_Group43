package pt.ua.tqs.penedomove.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user/charges")
@Tag(name= "User: charges")
class ChargeController {

    private final ChargeService service;

    ChargeController(ChargeService service) {
        this.service= service;
    }

    @GetMapping
    @Operation(summary= "List what I still have to pay: trips and no-show fees")
    List<ChargeResponse> open(Authentication user) {
        return service.open(user.getName()).stream().map(ChargeResponse::of).toList();
    }

    @PostMapping("/{id}/pay")
    @Operation(summary= "Pay one of my open charges with my payment method")
    ChargeResponse pay(@PathVariable String id, Authentication user) {
        return ChargeResponse.of(service.pay(user.getName(), id));
    }
}
