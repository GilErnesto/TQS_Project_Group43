package pt.ua.tqs.penedomove.account;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Entity
@Table(name= "account")
class AccountEntity {

    @Id
    private UUID id;

    private String name;

    private String email;

    private String passwordHash;

    @Enumerated(EnumType.STRING)
    private Role role;

    @Enumerated(EnumType.STRING)
    private AccountStatus status;

    private UUID clientId;

    protected AccountEntity() {
    }

    static AccountEntity of(Account account) {
        var entity= new AccountEntity();
        entity.id= UUID.fromString(account.id());
        entity.name= account.name();
        entity.email= account.email();
        entity.passwordHash= account.passwordHash();
        entity.role= account.role();
        entity.status= account.status();
        entity.clientId= Uuids.orNull(account.clientId());
        return entity;
    }

    Account toDomain() {
        return new Account(id.toString(), name, email, passwordHash, role, Uuids.text(clientId), status);
    }
}
