package pt.ua.tqs.penedomove.maintenance;

import java.util.EnumSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
class RepairMapService {

    private final VehiclesInMaintenance vehicles;
    private final TicketBoardService board;

    RepairMapService(VehiclesInMaintenance vehicles, TicketBoardService board) {
        this.vehicles= vehicles;
        this.board= board;
    }

    List<VehicleToRepair> vehicles() {
        var tickets= board.open(EnumSet.noneOf(Urgency.class)).stream()
                .collect(Collectors.toMap(TicketView::vehicleCode, Function.identity(), (first, second) -> first));
        return vehicles.all().stream()
                .map(vehicle -> {
                    var ticket= tickets.get(vehicle.code());
                    return new VehicleToRepair(vehicle.code(), vehicle.type(), vehicle.hubCode(), vehicle.lat(),
                            vehicle.lon(), vehicle.lastReadingAt(),
                            ticket == null ? vehicle.alertFaultCode() : ticket.faultCode(), ticket);
                })
                .toList();
    }
}
