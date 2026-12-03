package pt.ua.tqs.penedomove.vehicle;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
class VehicleSearchService {

    private final VehicleSearchRepository repository;
    private final int minimumBattery;

    VehicleSearchService(
            VehicleSearchRepository repository,
            @Value("${penedomove.vehicle.minimum-battery-percent:20}") int minimumBattery) {
        this.repository= repository;
        this.minimumBattery= minimumBattery;
    }

    List<HubAvailability> search(VehicleSearch search) {
        var rowsByHub= repository.available(search, minimumBattery).stream()
                .collect(Collectors.groupingBy(AvailableVehicleRow::hubCode, LinkedHashMap::new, Collectors.toList()));
        return rowsByHub.values().stream().map(HubAvailability::of).toList();
    }
}
