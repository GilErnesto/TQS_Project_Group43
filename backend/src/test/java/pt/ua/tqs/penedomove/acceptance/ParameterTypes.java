package pt.ua.tqs.penedomove.acceptance;

import io.cucumber.java.ParameterType;
import java.util.Locale;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Readable names for domain values in feature files: "e-bike" for E_BIKE, "in-use" for IN_USE, "tourist" for TOURIST,
 * "blocking" for BLOCKING. A typo in a feature file then fails as an undefined step instead of reaching the database.
 */
public class ParameterTypes {

    @ParameterType("e-bike|e-scooter")
    public VehicleType vehicleType(String name) {
        return VehicleType.valueOf(constantName(name));
    }

    @ParameterType("available|reserved|in-use|unavailable|maintenance|retired")
    public VehicleState vehicleState(String name) {
        return VehicleState.valueOf(constantName(name));
    }

    @ParameterType("tourist|resident")
    public UserProfile userProfile(String name) {
        return UserProfile.valueOf(constantName(name));
    }

    @ParameterType("blocking|minor")
    public Severity severity(String name) {
        return Severity.valueOf(constantName(name));
    }

    static String readable(VehicleType type) {
        return type.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String constantName(String name) {
        return name.toUpperCase(Locale.ROOT).replace('-', '_');
    }
}
