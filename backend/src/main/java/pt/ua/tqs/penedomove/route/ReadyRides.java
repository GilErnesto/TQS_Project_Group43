package pt.ua.tqs.penedomove.route;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.HubRepository;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleUse;

/** What every kind of route needs to know about the vehicle before looking for a way. */
@Component
class ReadyRides {

    private static final Set<VehicleState> BOOKABLE_OR_BOOKED= Set.of(VehicleState.AVAILABLE, VehicleState.RESERVED);

    private final AccountRepository accounts;
    private final ResidentService residents;
    private final VehicleRegistry vehicles;
    private final VehicleUse vehicleUse;
    private final HubRepository hubs;
    private final DurationLimits limits;
    private final int safetyMarginPercent;

    ReadyRides(
            AccountRepository accounts,
            ResidentService residents,
            VehicleRegistry vehicles,
            VehicleUse vehicleUse,
            HubRepository hubs,
            DurationLimits limits,
            @Value("${penedomove.route.battery.safety-margin-percent:5}") int safetyMarginPercent) {
        this.accounts= accounts;
        this.residents= residents;
        this.vehicles= vehicles;
        this.vehicleUse= vehicleUse;
        this.hubs= hubs;
        this.limits= limits;
        this.safetyMarginPercent= safetyMarginPercent;
    }

    /** @throws RouteException if the user cannot see the vehicle, or it is not at a hub ready to be used */
    ReadyRide of(String userEmail, String vehicleCode) {
        var vehicle= vehicles.find(vehicleCode.strip().toUpperCase(Locale.ROOT))
                .filter(found -> permitted(userEmail, found))
                .orElseThrow(() -> RouteException.notFound("Vehicle not found."));
        var start= hubOf(vehicle);
        var maximumMinutes= limits.maximumMinutes(vehicle.clientId())
                .orElseThrow(() -> RouteException.conflict("The vehicle's client has not set its rules of use yet."));
        return new ReadyRide(vehicle, start, endsFor(vehicle, start), maximumMinutes,
                vehicle.batteryPercent() - safetyMarginPercent);
    }

    private boolean permitted(String userEmail, RegisteredVehicle vehicle) {
        var account= accounts.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalStateException("The authenticated account does not exist."));
        var profile= residents.isApprovedResident(account.id(), vehicle.clientId())
                ? UserProfile.RESIDENT : UserProfile.TOURIST;
        return vehicleUse.permitted(vehicle, profile);
    }

    private Hub hubOf(RegisteredVehicle vehicle) {
        if (vehicle.hubCode() == null || !BOOKABLE_OR_BOOKED.contains(vehicle.state())) {
            throw notReady();
        }
        return hubs.find(vehicle.hubCode()).orElseThrow(ReadyRides::notReady);
    }

    private static RouteException notReady() {
        return RouteException.conflict("The vehicle is not at a hub ready to be used.");
    }

    /** The hubs where the trip could end: those with free space, and its own, where it leaves a space. */
    private List<Hub> endsFor(RegisteredVehicle vehicle, Hub start) {
        return hubs.findAll(vehicle.clientId()).stream()
                .filter(hub -> hub.code().equals(start.code()) || hub.vehicles() < hub.capacity())
                .toList();
    }
}
