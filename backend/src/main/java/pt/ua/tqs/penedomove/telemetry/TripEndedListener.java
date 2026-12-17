package pt.ua.tqs.penedomove.telemetry;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import pt.ua.tqs.penedomove.booking.TripEnded;

@Component
class TripEndedListener {

    private final TelemetryStore store;

    TripEndedListener(TelemetryStore store) {
        this.store= store;
    }

    @EventListener
    void on(TripEnded event) {
        store.unlinkTrip(event.tripId());
    }
}
