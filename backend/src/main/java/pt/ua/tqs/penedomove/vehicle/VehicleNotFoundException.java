package pt.ua.tqs.penedomove.vehicle;

class VehicleNotFoundException extends RuntimeException {

    VehicleNotFoundException() {
        super("Vehicle not found");
    }
}
