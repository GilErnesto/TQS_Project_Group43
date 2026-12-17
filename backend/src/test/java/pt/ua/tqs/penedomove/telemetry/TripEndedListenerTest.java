package pt.ua.tqs.penedomove.telemetry;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.booking.TripEnded;

class TripEndedListenerTest {

    @Test
    void endingATripUnlinksItsReadings() {
        // Testa: ao terminar uma viagem, o ouvinte desliga da viagem as leituras de telemetria.
        // Como: entrega ao ouvinte um evento TripEnded com o identificador "trip-1" e um armazém simulado.
        // Espera: o armazém recebe unlinkTrip("trip-1").
        var store= mock(TelemetryStore.class);

        new TripEndedListener(store).on(new TripEnded("trip-1", "account-1", "charge-1", BigDecimal.ONE));

        verify(store).unlinkTrip("trip-1");
    }
}
