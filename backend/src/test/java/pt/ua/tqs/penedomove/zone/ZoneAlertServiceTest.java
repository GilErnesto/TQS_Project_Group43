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
        // Testa: que a listagem de alertas é feita pelo estado pedido.
        // Como: repositório simulado com um alerta OPEN; pede a lista com o estado OPEN.
        // Espera: a lista contém exatamente esse alerta.
        given(alerts.list(ZoneAlertStatus.OPEN)).willReturn(List.of(alert(ZoneAlertStatus.OPEN)));

        assertThat(service.alerts(ZoneAlertStatus.OPEN)).containsExactly(alert(ZoneAlertStatus.OPEN));
    }

    @Test
    void adminClosesAnOpenAlert() {
        // Testa: que um administrador fecha um alerta aberto com o seu nome e a hora atual.
        // Como: repositório simulado com o alerta a1 OPEN; chama close com o administrador de teste.
        // Espera: close do repositório recebe a1, o administrador e o instante fixo.
        given(alerts.find("a1")).willReturn(Optional.of(alert(ZoneAlertStatus.OPEN)));

        service.close("a1", "rui@penedomove.pt");

        verify(alerts).close("a1", "rui@penedomove.pt", NOW);
    }

    @Test
    void closedAlertCannotBeClosedAgain() {
        // Testa: que um alerta já fechado não pode ser fechado outra vez.
        // Como: repositório simulado com o alerta a1 CLOSED; tenta fechá-lo com o administrador de teste.
        // Espera: lança ZoneAlertClosedException e close do repositório nunca é chamado.
        given(alerts.find("a1")).willReturn(Optional.of(alert(ZoneAlertStatus.CLOSED)));

        assertThatThrownBy(() -> service.close("a1", "rui@penedomove.pt")).isInstanceOf(ZoneAlertClosedException.class);
        verify(alerts, never()).close(any(), any(), any());
    }

    @Test
    void unknownAlertIsNotFound() {
        // Testa: que fechar um alerta inexistente lança erro de não encontrado.
        // Como: repositório simulado sem o alerta "ghost"; tenta fechá-lo com o administrador de teste.
        // Espera: lança ZoneAlertNotFoundException.
        assertThatThrownBy(() -> service.close("ghost", "rui@penedomove.pt")).isInstanceOf(ZoneAlertNotFoundException.class);
    }
}
