package pt.ua.tqs.penedomove.vehicle;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name= "vehicle")
class VehicleEntity {

    @Id
    private UUID id;

    private String code;

    private UUID clientId;

    @Enumerated(EnumType.STRING)
    private VehicleType type;

    @Enumerated(EnumType.STRING)
    private VehicleState state;

    private int batteryPercent;

    private Instant lastReadingAt;

    @Version
    private Long version;

    protected VehicleEntity() {
    }

    static VehicleEntity create(Vehicle vehicle) {
        var entity= new VehicleEntity();
        entity.id= UUID.randomUUID();
        entity.code= vehicle.id();
        entity.update(vehicle);
        return entity;
    }

    void update(Vehicle vehicle) {
        clientId= UUID.fromString(vehicle.clientId());
        type= vehicle.type();
        state= vehicle.state();
        batteryPercent= vehicle.batteryPercent();
        lastReadingAt= vehicle.lastReadingAt();
    }

    Vehicle toDomain() {
        return new Vehicle(code, state, batteryPercent, lastReadingAt, clientId.toString(), type);
    }
}
