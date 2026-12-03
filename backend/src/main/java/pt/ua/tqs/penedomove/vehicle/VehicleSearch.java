package pt.ua.tqs.penedomove.vehicle;

import pt.ua.tqs.penedomove.hub.Location;

public record VehicleSearch(String hubCode, VehicleType type, Location origin) {

    static VehicleSearch of(String hubCode, VehicleType type, Double lat, Double lon) {
        return new VehicleSearch(blankToNull(hubCode), type, origin(lat, lon));
    }

    boolean sortedByDistance() {
        return origin != null;
    }

    private static Location origin(Double lat, Double lon) {
        if (lat == null && lon == null) {
            return null;
        }
        if (lat == null || lon == null) {
            throw new InvalidSearchException("Both lat and lon are needed to sort hubs by distance");
        }
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            throw new InvalidSearchException("The location is out of range");
        }
        return new Location(lat, lon);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
