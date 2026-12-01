package pt.ua.tqs.penedomove.zone;

class ZoneAlertClosedException extends RuntimeException {

    ZoneAlertClosedException() {
        super("The alert is already closed");
    }
}
