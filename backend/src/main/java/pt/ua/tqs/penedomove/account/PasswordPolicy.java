package pt.ua.tqs.penedomove.account;

import java.nio.charset.StandardCharsets;

final class PasswordPolicy {

    static final int MAXIMUM_BYTES= 72;

    private PasswordPolicy() {
    }

    static void require(String password, int minimumLength) {
        if (password.length() < minimumLength) {
            throw new WeakPasswordException(minimumLength);
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAXIMUM_BYTES) {
            throw new PasswordTooLongException();
        }
    }
}
