package pt.ua.tqs.penedomove.client;

import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.Role;

record UserResponse(String id, String name, String email, Role role) {

    static UserResponse of(Account account) {
        return new UserResponse(account.id(), account.name(), account.email(), account.role());
    }
}
