package pt.ua.tqs.penedomove.zone;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

record NewZone(
        @NotBlank(message= "The client is required") String clientId,
        @NotBlank(message= "The name is required") @Size(max= 100, message= "The name is too long") String name,
        @NotNull(message= "The area is required") JsonNode area) {
}
