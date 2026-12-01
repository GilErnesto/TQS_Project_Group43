package pt.ua.tqs.penedomove.vehicle;

class VehicleCodeTakenException extends RuntimeException {

    VehicleCodeTakenException() {
        super("A vehicle with this identifier already exists");
    }
}
