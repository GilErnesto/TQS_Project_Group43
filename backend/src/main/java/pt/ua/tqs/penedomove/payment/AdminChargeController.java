package pt.ua.tqs.penedomove.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: charges")
@RestController
class AdminChargeController {

    private final ChargeRefundService service;
    private final AdminChargeRepository charges;

    AdminChargeController(ChargeRefundService service, AdminChargeRepository charges) {
        this.service= service;
        this.charges= charges;
    }

    @Operation(summary= "The most recent charges with who paid, which vehicle and which client; optionally only one status")
    @GetMapping("/api/admin/charges")
    List<AdminCharge> list(@RequestParam(required= false) ChargeStatus status) {
        return charges.list(status);
    }

    @Operation(summary= "Give the money of a paid charge back to the user, and reverse the commission it left")
    @PostMapping("/api/admin/charges/{id}/refund")
    RefundedCharge refund(@PathVariable String id) {
        return service.refund(id);
    }
}
