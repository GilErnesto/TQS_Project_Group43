package pt.ua.tqs.penedomove.account;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name= "password_setup_token")
class PasswordSetupTokenEntity {

    @Id
    private String tokenHash;

    private UUID accountId;

    private Instant expiresAt;

    private boolean used;

    protected PasswordSetupTokenEntity() {
    }

    static PasswordSetupTokenEntity of(PasswordSetupToken token) {
        var entity= new PasswordSetupTokenEntity();
        entity.tokenHash= token.tokenHash();
        entity.accountId= UUID.fromString(token.accountId());
        entity.expiresAt= token.expiresAt();
        entity.used= token.used();
        return entity;
    }

    PasswordSetupToken toDomain() {
        return new PasswordSetupToken(tokenHash, accountId.toString(), expiresAt, used);
    }
}
