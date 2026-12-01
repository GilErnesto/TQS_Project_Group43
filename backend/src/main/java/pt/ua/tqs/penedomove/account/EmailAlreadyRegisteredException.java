package pt.ua.tqs.penedomove.account;

class EmailAlreadyRegisteredException extends RuntimeException {

    EmailAlreadyRegisteredException(String email) {
        super("The email " + email + " is already registered");
    }
}
