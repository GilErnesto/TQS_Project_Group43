package pt.ua.tqs.penedomove.vehicle;

class TransitionNotAllowedException extends RuntimeException {

    TransitionNotAllowedException(VehicleState from, VehicleState to) {
        super("A vehicle cannot go from %s to %s by hand".formatted(from, to));
    }
}
