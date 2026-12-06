package pt.ua.tqs.penedomove.account;

class SelfDeactivationException extends RuntimeException {

    SelfDeactivationException() {
        super("An admin cannot deactivate their own account");
    }
}
