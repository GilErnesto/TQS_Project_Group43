package pt.ua.tqs.penedomove.vehicle;

import jakarta.validation.constraints.NotBlank;

record MoveRequest(@NotBlank(message= "The hub is required") String hubCode) {
}
