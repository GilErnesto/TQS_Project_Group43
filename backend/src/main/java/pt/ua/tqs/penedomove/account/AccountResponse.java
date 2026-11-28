package pt.ua.tqs.penedomove.account;

record AccountResponse(String id, String name, String email, Role role) {

    static AccountResponse of(Account account) {
        return new AccountResponse(account.id(), account.name(), account.email(), account.role());
    }
}
