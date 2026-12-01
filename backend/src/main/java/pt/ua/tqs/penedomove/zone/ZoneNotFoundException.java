package pt.ua.tqs.penedomove.zone;

class ZoneNotFoundException extends RuntimeException {

    ZoneNotFoundException() {
        super("Zone not found");
    }
}
