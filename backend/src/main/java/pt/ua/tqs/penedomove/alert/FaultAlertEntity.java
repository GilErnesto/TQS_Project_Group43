package pt.ua.tqs.penedomove.alert;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import pt.ua.tqs.penedomove.persistence.Uuids;

@Entity
@Table(name= "fault_alert")
class FaultAlertEntity {

    @Id
    private UUID id;

    private UUID vehicleId;

    private UUID hubId;

    private String faultCode;

    private Instant readingAt;

    @Enumerated(EnumType.STRING)
    private AlertStatus status;

    private UUID ticketId;

    protected FaultAlertEntity() {
    }

    FaultAlertEntity(FaultAlert alert, UUID vehicleId, UUID hubId) {
        this.id= UUID.fromString(alert.id());
        this.vehicleId= vehicleId;
        this.hubId= hubId;
        this.faultCode= alert.faultCode();
        this.readingAt= alert.readingAt();
        this.status= alert.status();
        this.ticketId= alert.ticketId() == null ? null : UUID.fromString(alert.ticketId());
    }

    UUID vehicleId() {
        return vehicleId;
    }

    UUID hubId() {
        return hubId;
    }

    FaultAlert toDomain(String vehicleCode, String hubCode) {
        return new FaultAlert(id.toString(), vehicleCode, hubCode, faultCode, readingAt, status, Uuids.text(ticketId));
    }
}
