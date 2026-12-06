package pt.ua.tqs.penedomove.account;

import jakarta.validation.constraints.NotBlank;

record LoginRequest(
        @NotBlank(message= "The email is required") String email,
        @NotBlank(message= "The password is required") String password) {
}
