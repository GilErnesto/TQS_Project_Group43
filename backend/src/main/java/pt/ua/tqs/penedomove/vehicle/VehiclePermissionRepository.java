package pt.ua.tqs.penedomove.vehicle;

import java.util.Set;

interface VehiclePermissionRepository {

    Set<VehicleType> permittedTypes(String clientId, UserProfile profile);
}
