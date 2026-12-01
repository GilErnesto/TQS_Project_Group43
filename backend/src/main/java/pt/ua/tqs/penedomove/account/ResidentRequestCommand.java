package pt.ua.tqs.penedomove.account;

import jakarta.validation.constraints.NotBlank;

record ResidentRequestCommand(@NotBlank(message= "The client is required") String clientId) {
}
