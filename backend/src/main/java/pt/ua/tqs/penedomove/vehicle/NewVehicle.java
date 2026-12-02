package pt.ua.tqs.penedomove.vehicle;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record NewVehicle(
        @NotNull(message= "The identifier is required")
        @Pattern(regexp= "[A-Za-z0-9-]{2,20}", message= "The identifier has 2 to 20 letters, digits or hyphens")
        String code,
        @NotNull(message= "The type is required") VehicleType type,
        @NotBlank(message= "The model is required") @Size(max= 100, message= "The model is too long") String model,
        @NotBlank(message= "The client is required") String clientId,
        @NotBlank(message= "The hub is required") String hubCode) {
}
