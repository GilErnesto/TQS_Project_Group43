package pt.ua.tqs.penedomove.client;

import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.vehicle.Vehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRepository;

@Service
class ClientBackofficeService {

    private final AccountRepository accounts;
    private final VehicleRepository vehicles;

    ClientBackofficeService(AccountRepository accounts, VehicleRepository vehicles) {
        this.accounts= accounts;
        this.vehicles= vehicles;
    }

    List<Vehicle> vehicles(String managerEmail) {
        return vehicles.findByClientId(organisationOf(managerEmail));
    }

    Vehicle vehicle(String managerEmail, String vehicleId) {
        var clientId= organisationOf(managerEmail);
        return vehicles.findById(vehicleId)
                .filter(vehicle -> clientId.equals(vehicle.clientId()))
                .orElseThrow(ResourceNotFoundException::new);
    }

    List<Account> users(String managerEmail) {
        return accounts.findByClientId(organisationOf(managerEmail));
    }

    Account user(String managerEmail, String accountId) {
        var clientId= organisationOf(managerEmail);
        return accounts.findById(accountId)
                .filter(account -> clientId.equals(account.clientId()))
                .orElseThrow(ResourceNotFoundException::new);
    }

    private String organisationOf(String managerEmail) {
        return accounts.findByEmail(managerEmail)
                .map(Account::clientId)
                .orElseThrow(() -> new AccessDeniedException("The account has no organisation"));
    }
}
