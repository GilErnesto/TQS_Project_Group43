package pt.ua.tqs.penedomove.hub;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record NewHub(
        @NotNull(message= "The code is required")
        @Pattern(regexp= "[A-Za-z0-9-]{2,20}", message= "The code has 2 to 20 letters, digits or hyphens")
        String code,
        @NotBlank(message= "The client is required") String clientId,
        @NotBlank(message= "The name is required") @Size(max= 100, message= "The name is too long") String name,
        @NotNull(message= "The location is required") @Valid Location location,
        @NotNull(message= "The capacity is required") @Min(value= 1, message= "The capacity is at least 1") Integer capacity) {

    HubTerms terms() {
        return new HubTerms(name.strip(), location, capacity);
    }
}
