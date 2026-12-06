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
        // Testa: que uma leitura de um veículo sem viagem ativa não é verificada contra as zonas.
        // Como: activeTrip devolve vazio para EB-001; chama on com a leitura de posição.
        // Espera: os repositórios de zonas e de notificações não são usados.
        given(alerts.activeTrip("EB-001")).willReturn(Optional.empty());

        monitor.on(READING);

        verifyNoInteractions(zones, notifications);
    }

    @Test
    void clientWithoutZonesRaisesNothing() {
        // Testa: que um cliente sem zonas ativas não gera alertas nem notificações.
        // Como: zones.check devolve ZoneCheck(false, false, null) para o cliente c1; chama on com a leitura.
        // Espera: open de alertas nunca é chamado e não há notificações.
        given(zones.check("c1", 40.0, -8.0)).willReturn(new ZoneCheck(false, false, null));

        monitor.on(READING);

        verify(alerts, never()).open(any());
        verifyNoInteractions(notifications);
    }

    @Test
    void firstReadingOutsideRaisesAnAlertAndWarnsTheUser() {
        // Testa: que a primeira leitura fora da zona abre um alerta e notifica o utilizador da viagem.
        // Como: zona simulada que indica fora da zona com z1 como a mais próxima; chama on com a leitura.
        // Espera: open recebe o NewZoneAlert da viagem t1 com u1, z1 e a posição, e a notificação ZONE_EXIT é criada.
        outside();

        monitor.on(READING);

        verify(alerts).open(new NewZoneAlert("t1", "EB-001", "u1", "z1", 40.0, -8.0, READ_AT, NOW));
        verify(notifications).add("u1", "ZONE_EXIT", "O veículo EB-001 saiu da zona permitida. Volte à zona.", NOW);
    }

    @Test
    void laterReadingsOutsideOnlyMoveTheOpenAlert() {
        // Testa: que leituras seguintes fora da zona só movem a posição de um alerta já aberto.
        // Como: zona fora e episódio OPEN a1 simulados; chama on com a leitura.
        // Espera: updatePosition recebe a1, a posição e a hora da leitura; open e notificações não são chamados.
        outside();
        given(alerts.currentEpisode("t1")).willReturn(Optional.of(new Episode("a1", ZoneAlertStatus.OPEN)));

        monitor.on(READING);

        verify(alerts).updatePosition("a1", 40.0, -8.0, READ_AT);
        verify(alerts, never()).open(any());
        verifyNoInteractions(notifications);
    }

    @Test
    void alertClosedByAnAdminStaysClosedWhileTheVehicleIsStillOutside() {
        // Testa: que um alerta fechado pelo administrador não reabre nem se move enquanto o veículo está fora.
        // Como: zona fora e episódio CLOSED a1 simulados; chama on com a leitura.
        // Espera: open e updatePosition nunca são chamados.
        outside();
        given(alerts.currentEpisode("t1")).willReturn(Optional.of(new Episode("a1", ZoneAlertStatus.CLOSED)));

        monitor.on(READING);

        verify(alerts, never()).open(any());
        verify(alerts, never()).updatePosition(any(), anyDouble(), anyDouble(), any());
    }

    @Test
    void returningToTheZoneEndsTheEpisode() {
        // Testa: que voltar à zona termina o episódio do alerta aberto.
        // Como: zona dentro e episódio OPEN a1 simulados; chama on com a leitura.
        // Espera: endEpisode recebe a1 e a hora da leitura.
        inside();
        given(alerts.currentEpisode("t1")).willReturn(Optional.of(new Episode("a1", ZoneAlertStatus.OPEN)));

        monitor.on(READING);

        verify(alerts).endEpisode("a1", READ_AT);
    }

    @Test
    void readingInsideWithoutAnEpisodeDoesNothing() {
        // Testa: que uma leitura dentro da zona sem episódio aberto não faz nada.
        // Como: zona dentro e sem episódio simulados; chama on com a leitura.
        // Espera: endEpisode e open nunca são chamados.
        inside();

        monitor.on(READING);

        verify(alerts, never()).endEpisode(any(), any());
        verify(alerts, never()).open(any());
    }
}
