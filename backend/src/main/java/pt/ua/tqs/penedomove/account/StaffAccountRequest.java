package pt.ua.tqs.penedomove.account;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

record StaffAccountRequest(
        @NotBlank(message= "The name is required") String name,
        @NotBlank(message= "A valid email is required") @Email(message= "A valid email is required") String email,
        @NotNull(message= "The role is required") Role role,
        String clientId) {
}
