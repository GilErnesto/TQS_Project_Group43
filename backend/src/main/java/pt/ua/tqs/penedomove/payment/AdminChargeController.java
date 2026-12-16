package pt.ua.tqs.penedomove.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: charges")
@RestController
class AdminChargeController {

    private final ChargeRefundService service;

    AdminChargeController(ChargeRefundService service) {
        this.service= service;
    }

    @Operation(summary= "Give the money of a paid charge back to the user, and reverse the commission it left")
    @PostMapping("/api/admin/charges/{id}/refund")
    RefundedCharge refund(@PathVariable String id) {
        return service.refund(id);
    }
}
