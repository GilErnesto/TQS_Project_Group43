package pt.ua.tqs.penedomove.account;

public record Account(String id, String name, String email, String passwordHash, Role role, String clientId, AccountStatus status) {

    @Override
    public String toString() {
        return "Account[id=" + id + ", email=" + email + ", role=" + role + "]";
    }
}
