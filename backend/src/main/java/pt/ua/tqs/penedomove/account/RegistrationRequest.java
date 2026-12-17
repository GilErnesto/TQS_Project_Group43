package pt.ua.tqs.penedomove.account;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

record RegistrationRequest(
        @NotBlank(message= "The name is required") String name,
        @NotBlank(message= "A valid email is required") @Email(message= "A valid email is required") String email,
        @NotBlank(message= "The password is required") String password,
        @AssertTrue(message= "The terms of service and of use of the equipment must be accepted")
                boolean acceptedTerms,
        String residentOfClientId) {

    @Override
    public String toString() {
        return "RegistrationRequest[email=" + email + "]";
    }
}
