package pt.ua.tqs.penedomove.organisation;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name= "client")
class ClientEntity {

    @Id
    private UUID id;

    private String name;

    @Enumerated(EnumType.STRING)
    private ClientType type;

    protected ClientEntity() {
    }

    static ClientEntity of(Client client) {
        var entity= new ClientEntity();
        entity.id= UUID.fromString(client.id());
        entity.name= client.name();
        entity.type= client.type();
        return entity;
    }

    Client toDomain() {
        return new Client(id.toString(), name, type);
    }
}
