package pt.ua.tqs.penedomove.account;

record AccountResponse(String id, String name, String email, Role role, String clientId, AccountStatus status) {

    static AccountResponse of(Account account) {
        return new AccountResponse(account.id(), account.name(), account.email(), account.role(), account.clientId(), account.status());
    }
}
