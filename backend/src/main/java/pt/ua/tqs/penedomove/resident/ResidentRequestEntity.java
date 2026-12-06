package pt.ua.tqs.penedomove.resident;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name= "resident_request")
class ResidentRequestEntity {

    @Id
    private UUID id;

    private UUID accountId;

    private UUID clientId;

    @Enumerated(EnumType.STRING)
    private ResidentStatus status;

    private Instant requestedAt;

    protected ResidentRequestEntity() {
    }

    static ResidentRequestEntity of(ResidentRequest request) {
        var entity= new ResidentRequestEntity();
        entity.id= UUID.fromString(request.id());
        entity.accountId= UUID.fromString(request.accountId());
        entity.clientId= UUID.fromString(request.clientId());
        entity.status= request.status();
        entity.requestedAt= request.requestedAt();
        return entity;
    }

    ResidentRequest toDomain() {
        return new ResidentRequest(id.toString(), accountId.toString(), clientId.toString(), status, requestedAt);
    }
}
