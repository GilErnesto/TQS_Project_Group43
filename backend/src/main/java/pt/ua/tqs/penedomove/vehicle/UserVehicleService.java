package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.resident.ResidentService;

@Service
class UserVehicleService {

    private final VehicleRepository vehicles;
    private final VehiclePermissionRepository permissions;
    private final AccountRepository accounts;
    private final ResidentService residents;

    UserVehicleService(
            VehicleRepository vehicles,
            VehiclePermissionRepository permissions,
            AccountRepository accounts,
            ResidentService residents) {
        this.vehicles= vehicles;
        this.permissions= permissions;
        this.accounts= accounts;
        this.residents= residents;
    }

    List<Vehicle> vehicles(String userEmail, String clientId) {
        var account= accounts.findByEmail(userEmail).orElseThrow(() -> new AccessDeniedException("Unknown account"));
        var profile= residents.isApprovedResident(account.id(), clientId) ? UserProfile.RESIDENT : UserProfile.TOURIST;
        var permitted= permissions.permittedTypes(clientId, profile);
        return vehicles.findByClientId(clientId).stream()
                .filter(vehicle -> permitted.contains(vehicle.type()))
                .toList();
    }
}
