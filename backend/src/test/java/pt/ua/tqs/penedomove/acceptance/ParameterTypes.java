package pt.ua.tqs.penedomove.acceptance;

import io.cucumber.java.ParameterType;
import java.util.Locale;
import pt.ua.tqs.penedomove.maintenance.Billing;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.maintenance.TicketStatus;
import pt.ua.tqs.penedomove.maintenance.Urgency;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * Readable names for domain values in feature files: "e-bike" for E_BIKE, "in-use" for IN_USE, "tourist" for TOURIST,
 * "blocking" for BLOCKING,
 * "due soon" for DUE_SOON. A typo in a feature file then fails as an undefined step instead of reaching the database.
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

    @ParameterType("open|assigned|closed")
    public TicketStatus ticketStatus(String name) {
        return TicketStatus.valueOf(constantName(name));
    }

    @ParameterType("free|charged")
    public Billing billing(String name) {
        return Billing.valueOf(constantName(name));
    }

    /** The urgencies that are highlighted; a ticket that is not highlighted is ON_TRACK. */
    @ParameterType("overdue|due soon")
    public Urgency highlight(String name) {
        return Urgency.valueOf(constantName(name.replace(' ', '-')));
    }

    static String readable(VehicleType type) {
        return type.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String constantName(String name) {
        return name.toUpperCase(Locale.ROOT).replace('-', '_');
    }
}
