package pt.ua.tqs.penedomove.zone;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.notification.NotificationRepository;
import pt.ua.tqs.penedomove.vehicle.VehiclePositionReported;

class ZoneExitMonitorTest {

    private static final Instant READ_AT= Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW= Instant.parse("2026-12-01T10:00:01Z");
    private static final VehiclePositionReported READING= new VehiclePositionReported("EB-001", 40.0, -8.0, READ_AT);
    private static final ActiveTrip TRIP= new ActiveTrip("t1", "u1", "c1");

    private ZoneRepository zones;
    private ZoneAlertRepository alerts;
    private NotificationRepository notifications;
    private ZoneExitMonitor monitor;

    @BeforeEach
    void setUp() {
        zones= mock(ZoneRepository.class);
        alerts= mock(ZoneAlertRepository.class);
        notifications= mock(NotificationRepository.class);
        monitor= new ZoneExitMonitor(zones, alerts, notifications, Clock.fixed(NOW, ZoneOffset.UTC));
        given(alerts.activeTrip("EB-001")).willReturn(Optional.of(TRIP));
    }

    private void outside() {
        given(zones.check("c1", 40.0, -8.0)).willReturn(new ZoneCheck(true, false, "z1"));
    }

    private void inside() {
        given(zones.check("c1", 40.0, -8.0)).willReturn(new ZoneCheck(true, true, null));
    }

    @Test
    void vehicleWithoutAnActiveTripIsNotChecked() {
        given(alerts.activeTrip("EB-001")).willReturn(Optional.empty());

        monitor.on(READING);

        verifyNoInteractions(zones, notifications);
    }

    @Test
    void clientWithoutZonesRaisesNothing() {
        given(zones.check("c1", 40.0, -8.0)).willReturn(new ZoneCheck(false, false, null));

        monitor.on(READING);

        verify(alerts, never()).open(any());
        verifyNoInteractions(notifications);
    }

    @Test
    void firstReadingOutsideRaisesAnAlertAndWarnsTheUser() {
        outside();

        monitor.on(READING);

        verify(alerts).open(new NewZoneAlert("t1", "EB-001", "u1", "z1", 40.0, -8.0, READ_AT, NOW));
        verify(notifications).add("u1", "ZONE_EXIT", "O veículo EB-001 saiu da zona permitida. Volte à zona.", NOW);
    }

    @Test
    void laterReadingsOutsideOnlyMoveTheOpenAlert() {
        outside();
        given(alerts.currentEpisode("t1")).willReturn(Optional.of(new Episode("a1", ZoneAlertStatus.OPEN)));

        monitor.on(READING);

        verify(alerts).updatePosition("a1", 40.0, -8.0, READ_AT);
        verify(alerts, never()).open(any());
        verifyNoInteractions(notifications);
    }

    @Test
    void alertClosedByAnAdminStaysClosedWhileTheVehicleIsStillOutside() {
        outside();
        given(alerts.currentEpisode("t1")).willReturn(Optional.of(new Episode("a1", ZoneAlertStatus.CLOSED)));

        monitor.on(READING);

        verify(alerts, never()).open(any());
        verify(alerts, never()).updatePosition(any(), anyDouble(), anyDouble(), any());
    }

    @Test
    void returningToTheZoneEndsTheEpisode() {
        inside();
        given(alerts.currentEpisode("t1")).willReturn(Optional.of(new Episode("a1", ZoneAlertStatus.OPEN)));

        monitor.on(READING);

        verify(alerts).endEpisode("a1", READ_AT);
    }

    @Test
    void readingInsideWithoutAnEpisodeDoesNothing() {
        inside();

        monitor.on(READING);

        verify(alerts, never()).endEpisode(any(), any());
        verify(alerts, never()).open(any());
    }
}
