package pt.ua.tqs.penedomove.organisation;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name= "client")
class ClientEntity {

    @Id
    private UUID id;

    private String name;

    @Enumerated(EnumType.STRING)
    private ClientType type;

    private BigDecimal commissionPct= BigDecimal.ZERO;

    private BigDecimal slaAvailabilityTargetPct;

    private BigDecimal slaTicketTargetPct;

    private Instant removedAt;

    protected ClientEntity() {
    }

    static ClientEntity of(Client client) {
        var entity= new ClientEntity();
        entity.id= UUID.fromString(client.id());
        entity.name= client.name();
        entity.type= client.type();
        return entity;
    }

    static ClientEntity of(ClientDetails client) {
        var entity= new ClientEntity();
        entity.id= UUID.fromString(client.id());
        entity.name= client.name();
        entity.type= client.type();
        entity.commissionPct= client.commissionPct();
        entity.slaAvailabilityTargetPct= client.slaAvailabilityTargetPct();
        entity.slaTicketTargetPct= client.slaTicketTargetPct();
        return entity;
    }

    void markRemoved(Instant at) {
        removedAt= at;
    }

    Client toDomain() {
        return new Client(id.toString(), name, type);
    }

    ClientDetails toDetails() {
        return ClientDetails.of(id.toString(),
                new ClientTerms(name, type, slaAvailabilityTargetPct, slaTicketTargetPct, commissionPct));
    }
}
