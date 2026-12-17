package pt.ua.tqs.penedomove.account;

import jakarta.validation.constraints.NotBlank;

record PasswordSetupRequest(
        @NotBlank(message= "The setup token is required") String token,
        @NotBlank(message= "The password is required") String password) {

    @Override
    public String toString() {
        return "PasswordSetupRequest[]";
    }
}
