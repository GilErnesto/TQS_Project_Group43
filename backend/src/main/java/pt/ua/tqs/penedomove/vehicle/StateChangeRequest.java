package pt.ua.tqs.penedomove.vehicle;

import jakarta.validation.constraints.NotNull;

record StateChangeRequest(@NotNull(message= "The state is required") VehicleState state) {
}
