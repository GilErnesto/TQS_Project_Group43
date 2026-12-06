package pt.ua.tqs.penedomove.kpi;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.kpi.UsageKpiRepository.VehicleTypeUsage;

@Service
public class UsageKpiService {

    private final UsageKpiRepository repository;
    private final Clock clock;

    UsageKpiService(UsageKpiRepository repository, Clock clock) {
        this.repository= repository;
        this.clock= clock;
    }

    public UsageKpis usage(String clientId, KpiPeriod period, LocalDate date) {
        var now= clock.instant();
        var range= period.range(date != null ? date : LocalDate.ofInstant(now, KpiPeriod.ZONE));
        var countedUntil= now.isBefore(range.end()) ? now : range.end();
        var elapsed= Math.max(0, Duration.between(range.start(), countedUntil).toSeconds());

        var byHub= repository.byHub(clientId, range.start(), range.end()).stream()
                .map(hub -> new HubKpi(
                        hub.hubCode(),
                        hub.hubName(),
                        hub.trips(),
                        minutes(hub.secondsInUse()),
                        rate(hub.secondsInUse(), hub.capacity(), elapsed)))
                .toList();
        var types= repository.byVehicleType(clientId, range.start(), range.end());
        var byVehicleType= types.stream()
                .map(type -> new VehicleTypeKpi(
                        type.type(),
                        type.trips(),
                        minutes(type.secondsInUse()),
                        rate(type.secondsInUse(), type.vehicles(), elapsed)))
                .toList();

        var trips= types.stream().mapToLong(VehicleTypeUsage::trips).sum();
        var seconds= types.stream().mapToLong(VehicleTypeUsage::secondsInUse).sum();
        var vehicles= types.stream().mapToLong(VehicleTypeUsage::vehicles).sum();
        var total= new Usage(trips, minutes(seconds), rate(seconds, vehicles, elapsed));
        return new UsageKpis(period, range.from(), range.to(), total, byHub, byVehicleType);
    }

    private static long minutes(long seconds) {
        return Math.round(seconds / 60.0);
    }

    private static double rate(long secondsInUse, long vehicles, long elapsedSeconds) {
        if (vehicles == 0 || elapsedSeconds == 0) {
            return 0;
        }
        return Math.round(10_000.0 * secondsInUse / (vehicles * elapsedSeconds)) / 10_000.0;
    }
}
