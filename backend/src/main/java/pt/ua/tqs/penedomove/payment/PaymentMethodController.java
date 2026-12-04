package pt.ua.tqs.penedomove.payment;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The logged in user's single payment method. Answers never contain card or phone data. */
@RestController
@RequestMapping("/api/user/payment-method")
class PaymentMethodController {

    private final PaymentMethodService service;

    PaymentMethodController(PaymentMethodService service) {
        this.service= service;
    }

    @GetMapping
    PaymentMethodResponse current(Authentication user) {
        return service.current(user.getName())
                .map(PaymentMethodResponse::of)
                .orElseThrow(PaymentMethodNotFoundException::new);
    }

    @PutMapping
    PaymentMethodResponse register(@RequestBody PaymentMethodRequest request, Authentication user) {
        return PaymentMethodResponse.of(service.register(user.getName(), request.toDetails()));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(Authentication user) {
        service.remove(user.getName());
    }
}
