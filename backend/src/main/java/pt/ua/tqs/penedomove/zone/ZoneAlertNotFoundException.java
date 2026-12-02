package pt.ua.tqs.penedomove.zone;

class ZoneAlertNotFoundException extends RuntimeException {

    ZoneAlertNotFoundException() {
        super("Alert not found");
    }
}
