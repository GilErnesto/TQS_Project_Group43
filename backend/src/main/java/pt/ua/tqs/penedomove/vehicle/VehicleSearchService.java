package pt.ua.tqs.penedomove.vehicle;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.resident.ResidentService;

@Service
class VehicleSearchService {

    private final VehicleSearchRepository repository;
    private final VehiclePermissionRepository permissions;
    private final AccountRepository accounts;
    private final ResidentService residents;
    private final int minimumBattery;

    VehicleSearchService(
            VehicleSearchRepository repository,
            VehiclePermissionRepository permissions,
            AccountRepository accounts,
            ResidentService residents,
            @Value("${penedomove.vehicle.minimum-battery-percent:20}") int minimumBattery) {
        this.repository= repository;
        this.permissions= permissions;
        this.accounts= accounts;
        this.residents= residents;
        this.minimumBattery= minimumBattery;
    }

    /**
     * Available vehicles grouped by hub, keeping only the types the user's profile may use at each vehicle's client
     * (BR9). The user is a resident only for the clients that approved them; for any other client, a tourist.
     */
    List<HubAvailability> search(String userEmail, VehicleSearch search) {
        var account= accounts.findByEmail(userEmail).orElseThrow(() -> new AccessDeniedException("Unknown account"));
        var residentOf= residents.approvedClientIds(account.id());
        var permittedByClient= new HashMap<String, Set<VehicleType>>();
        var rowsByHub= repository.available(search, minimumBattery).stream()
                .filter(row -> permittedByClient
                        .computeIfAbsent(row.clientId(), clientId -> permittedTypes(clientId, residentOf))
                        .contains(row.type()))
                .collect(Collectors.groupingBy(AvailableVehicleRow::hubCode, LinkedHashMap::new, Collectors.toList()));
        return rowsByHub.values().stream().map(HubAvailability::of).toList();
    }

    private Set<VehicleType> permittedTypes(String clientId, Set<String> residentOf) {
        var profile= residentOf.contains(clientId) ? UserProfile.RESIDENT : UserProfile.TOURIST;
        return permissions.permittedTypes(clientId, profile);
    }
}
