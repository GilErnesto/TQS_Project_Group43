package pt.ua.tqs.penedomove.account;

class SelfRoleChangeException extends RuntimeException {

    SelfRoleChangeException() {
        super("An admin cannot change their own role");
    }
}
