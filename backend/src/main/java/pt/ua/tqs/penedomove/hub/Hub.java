package pt.ua.tqs.penedomove.hub;

public record Hub(String code, String clientId, String name, Location location, int capacity, long vehicles) {

    public HubTerms terms() {
        return new HubTerms(name, location, capacity);
    }
}
