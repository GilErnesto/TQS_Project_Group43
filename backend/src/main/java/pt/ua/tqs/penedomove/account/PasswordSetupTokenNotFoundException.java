package pt.ua.tqs.penedomove.account;

class PasswordSetupTokenNotFoundException extends RuntimeException {

    PasswordSetupTokenNotFoundException() {
        super("Unknown password setup link");
    }
}
