package pt.ua.tqs.penedomove.account;

class PasswordSetupTokenExpiredException extends RuntimeException {

    PasswordSetupTokenExpiredException() {
        super("The password setup link has expired or was already used");
    }
}
