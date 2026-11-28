package pt.ua.tqs.penedomove.account;

class AccountNotFoundException extends RuntimeException {

    AccountNotFoundException(String id) {
        super("Account not found: " + id);
    }
}
