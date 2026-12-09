package pt.ua.tqs.penedomove.maintenance;

import org.springframework.stereotype.Service;

/** A rider reports a fault of the vehicle of a trip they ended; it opens the same ticket a technician would. */
@Service
class UserFaultService {

    private final RiderTrips trips;
    private final MaintenanceTicketService tickets;

    UserFaultService(RiderTrips trips, MaintenanceTicketService tickets) {
        this.trips= trips;
        this.tickets= tickets;
    }

    MaintenanceTicket report(String email, FaultReportRequest request) {
        var vehicle= trips.vehicleOfEndedTrip(email, request.tripId())
                .orElseThrow(() -> new TicketNotFoundException("Trip not found"));
        return tickets.open(email, new OpenTicketRequest(vehicle, request.faultCode(), request.severity()));
    }
}
