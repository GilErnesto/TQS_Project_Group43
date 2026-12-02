package pt.ua.tqs.penedomove.organisation;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

record ClientRequest(
        @NotBlank(message= "The name is required") @Size(max= 200, message= "The name is too long") String name,
        @NotNull(message= "The type is required") ClientType type,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer= 3, fraction= 2) BigDecimal slaAvailabilityTargetPct,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer= 3, fraction= 2) BigDecimal slaTicketTargetPct,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer= 3, fraction= 2) BigDecimal commissionPct) {

    ClientTerms terms() {
        return new ClientTerms(name.strip(), type, slaAvailabilityTargetPct, slaTicketTargetPct, commissionPct);
    }
}
