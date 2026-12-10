package pt.ua.tqs.penedomove.maintenance;

import org.springframework.stereotype.Service;

/**
 * A rider reports a fault of the vehicle of the trip in progress. It opens the same ticket a technician would, and the
 * vehicle leaves service at once; the trip goes on until the rider ends it.
 */
@Service
class UserFaultService {

    private final RiderTrips trips;
    private final MaintenanceTicketService tickets;

    UserFaultService(RiderTrips trips, MaintenanceTicketService tickets) {
        this.trips= trips;
        this.tickets= tickets;
    }

    MaintenanceTicket report(String email, FaultReportRequest request) {
        var vehicle= trips.vehicleOfActiveTrip(email)
                .orElseThrow(() -> new TicketNotFoundException("You have no trip in progress."));
        return tickets.openDuringTrip(email, new OpenTicketRequest(vehicle, request.faultCode(), request.severity()));
    }
}
