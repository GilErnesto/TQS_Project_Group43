package pt.ua.tqs.penedomove.security;

public interface DeactivatedAccountCheck {

    boolean isDeactivated(String username);
}
