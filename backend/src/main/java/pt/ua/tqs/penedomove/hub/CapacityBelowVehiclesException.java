package pt.ua.tqs.penedomove.hub;

class CapacityBelowVehiclesException extends RuntimeException {

    CapacityBelowVehiclesException() {
        super("The capacity cannot be lower than the vehicles at the hub");
    }
}
