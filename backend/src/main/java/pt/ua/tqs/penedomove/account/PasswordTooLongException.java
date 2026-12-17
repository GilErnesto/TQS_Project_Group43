package pt.ua.tqs.penedomove.account;

class PasswordTooLongException extends RuntimeException {

    PasswordTooLongException() {
        super("The password must have at most 72 bytes");
    }
}
