package pt.ua.tqs.penedomove.account;

import jakarta.validation.constraints.NotNull;

record RoleChangeRequest(@NotNull(message= "The role is required") Role role) {
}
