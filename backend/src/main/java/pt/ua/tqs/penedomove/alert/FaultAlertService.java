package pt.ua.tqs.penedomove.alert;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.maintenance.TicketOpened;
import pt.ua.tqs.penedomove.vehicle.VehicleFaulted;

@Service
class FaultAlertService {

    private final FaultAlertRepository repository;
    private final ObjectProvider<TicketOpener> ticketOpener;

    FaultAlertService(FaultAlertRepository repository, ObjectProvider<TicketOpener> ticketOpener) {
        this.repository= repository;
        this.ticketOpener= ticketOpener;
    }

    @EventListener
    void onVehicleFaulted(VehicleFaulted fault) {
        repository.add(new FaultAlert(
                UUID.randomUUID().toString(),
                fault.vehicleId(),
                fault.hubId(),
                fault.faultCode(),
                fault.readingAt(),
                AlertStatus.OPEN,
                null));
    }

    @EventListener
    void onTicketOpened(TicketOpened opened) {
        repository.findOpenByVehicle(opened.vehicleId()).forEach(alert -> repository.replace(new FaultAlert(
                alert.id(), alert.vehicleId(), alert.hubId(), alert.faultCode(), alert.readingAt(),
                AlertStatus.TICKETED, opened.ticketId())));
    }

    List<FaultAlert> openAlerts() {
        return repository.findByStatus(AlertStatus.OPEN).stream()
                .sorted(Comparator.comparing(FaultAlert::readingAt).reversed())
                .toList();
    }

    /** One transaction: the ticket and the link from the alert to it are stored together, or neither is. */
    @Transactional
    FaultAlert openTicket(String alertId, Severity severity, String technician) {
        var alert= repository.findById(alertId).orElseThrow(() -> new AlertNotFoundException(alertId));
        if (alert.status() == AlertStatus.TICKETED) {
            throw new AlertAlreadyTicketedException(alertId);
        }
        var opener= ticketOpener.getIfAvailable();
        if (opener == null) {
            throw new TicketingUnavailableException();
        }
        var ticketId= opener.open(alert, severity, technician);
        var ticketed= new FaultAlert(
                alert.id(), alert.vehicleId(), alert.hubId(), alert.faultCode(), alert.readingAt(),
                AlertStatus.TICKETED, ticketId);
        repository.replace(ticketed);
        return ticketed;
    }
}
