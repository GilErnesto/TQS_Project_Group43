package pt.ua.tqs.penedomove.zone;

import java.time.Clock;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ZoneAlertService {

    private final ZoneAlertRepository alerts;
    private final Clock clock;

    ZoneAlertService(ZoneAlertRepository alerts, Clock clock) {
        this.alerts= alerts;
        this.clock= clock;
    }

    List<ZoneAlertView> alerts(ZoneAlertStatus status) {
        return alerts.list(status);
    }

    @Transactional
    ZoneAlertView close(String alertId, String adminEmail) {
        var alert= alerts.find(alertId).orElseThrow(ZoneAlertNotFoundException::new);
        if (alert.status() == ZoneAlertStatus.CLOSED) {
            throw new ZoneAlertClosedException();
        }
        alerts.close(alert.id(), adminEmail, clock.instant());
        return alerts.find(alert.id()).orElseThrow(ZoneAlertNotFoundException::new);
    }
}
