package pt.ua.tqs.penedomove.zone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ZoneAlertServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");

    private ZoneAlertRepository alerts;
    private ZoneAlertService service;

    @BeforeEach
    void setUp() {
        alerts= mock(ZoneAlertRepository.class);
        service= new ZoneAlertService(alerts, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static ZoneAlertView alert(ZoneAlertStatus status) {
        return new ZoneAlertView("a1", "EB-001", "Emma", "emma@a.com", "Centro", new Position(40.0, -8.0), NOW, NOW,
                status, null, null, null);
    }

    @Test
    void listsAlertsByStatus() {
        given(alerts.list(ZoneAlertStatus.OPEN)).willReturn(List.of(alert(ZoneAlertStatus.OPEN)));

        assertThat(service.alerts(ZoneAlertStatus.OPEN)).containsExactly(alert(ZoneAlertStatus.OPEN));
    }

    @Test
    void adminClosesAnOpenAlert() {
        given(alerts.find("a1")).willReturn(Optional.of(alert(ZoneAlertStatus.OPEN)));

        service.close("a1", "rui@penedomove.pt");

        verify(alerts).close("a1", "rui@penedomove.pt", NOW);
    }

    @Test
    void closedAlertCannotBeClosedAgain() {
        given(alerts.find("a1")).willReturn(Optional.of(alert(ZoneAlertStatus.CLOSED)));

        assertThatThrownBy(() -> service.close("a1", "rui@penedomove.pt")).isInstanceOf(ZoneAlertClosedException.class);
        verify(alerts, never()).close(any(), any(), any());
    }

    @Test
    void unknownAlertIsNotFound() {
        assertThatThrownBy(() -> service.close("ghost", "rui@penedomove.pt")).isInstanceOf(ZoneAlertNotFoundException.class);
    }
}
