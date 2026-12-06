package pt.ua.tqs.penedomove.vehicle;

class VehicleUnderRepairException extends RuntimeException {

    VehicleUnderRepairException() {
        super("The vehicle has an open maintenance ticket and stays in maintenance until the ticket is closed.");
    }
}
