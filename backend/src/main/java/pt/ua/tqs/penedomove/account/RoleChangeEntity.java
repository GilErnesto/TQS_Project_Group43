package pt.ua.tqs.penedomove.account;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name= "role_change")
class RoleChangeEntity {

    @Id
    private UUID id;

    private UUID accountId;

    @Enumerated(EnumType.STRING)
    private Role fromRole;

    @Enumerated(EnumType.STRING)
    private Role toRole;

    private UUID authorId;

    private Instant changedAt;

    protected RoleChangeEntity() {
    }

    RoleChangeEntity(UUID accountId, Role fromRole, Role toRole, UUID authorId, Instant changedAt) {
        this.id= UUID.randomUUID();
        this.accountId= accountId;
        this.fromRole= fromRole;
        this.toRole= toRole;
        this.authorId= authorId;
        this.changedAt= changedAt;
    }

    UUID accountId() {
        return accountId;
    }

    Role fromRole() {
        return fromRole;
    }

    Role toRole() {
        return toRole;
    }

    UUID authorId() {
        return authorId;
    }

    Instant changedAt() {
        return changedAt;
    }
}
