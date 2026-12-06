package pt.ua.tqs.penedomove.vehicle;

import java.util.List;

interface VehicleSearchRepository {

    /**
     * Available vehicles with at least the given battery, at hubs that were not removed. Rows come sorted by
     * distance from the search origin when there is one, then by hub code, then by battery (highest first). Each row
     * carries the client that owns the vehicle, so the caller can apply that client's permissions.
     */
    List<AvailableVehicleRow> available(VehicleSearch search, int minimumBattery);
}
