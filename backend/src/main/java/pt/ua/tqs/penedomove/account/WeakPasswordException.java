package pt.ua.tqs.penedomove.account;

class WeakPasswordException extends RuntimeException {

    WeakPasswordException(int minimumLength) {
        super("The password must have at least " + minimumLength + " characters");
    }
}
