package pt.ua.tqs.penedomove.account;

import java.time.Instant;

record PasswordSetupToken(String tokenHash, String accountId, Instant expiresAt, boolean used) {
}
