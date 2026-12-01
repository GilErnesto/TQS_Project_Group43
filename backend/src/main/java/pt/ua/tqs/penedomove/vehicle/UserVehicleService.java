package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.resident.ResidentService;

@Service
class UserVehicleService {

    private final VehicleRepository vehicles;
    private final AccountRepository accounts;
    private final ResidentService residents;

    UserVehicleService(VehicleRepository vehicles, AccountRepository accounts, ResidentService residents) {
        this.vehicles= vehicles;
        this.accounts= accounts;
        this.residents= residents;
    }

    List<Vehicle> vehicles(String userEmail, String clientId) {
        var account= accounts.findByEmail(userEmail).orElseThrow(() -> new AccessDeniedException("Unknown account"));
        var resident= residents.isApprovedResident(account.id(), clientId);
        return vehicles.findByClientId(clientId).stream()
                .filter(vehicle -> resident || !vehicle.residentOnly())
                .toList();
    }
}
