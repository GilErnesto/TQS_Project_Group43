package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class UrgencyPolicyTest {

    private static final Instant DEADLINE= Instant.parse("2026-12-06T14:00:00Z");

    private final UrgencyPolicy policy= new UrgencyPolicy(Duration.ofHours(4));

    private static Instant before(Duration duration) {
        return DEADLINE.minus(duration);
    }

    @Test
    void exactlyFourHoursBeforeTheDeadlineIsDueSoon() {
        // Testa: a fronteira superior de DUE_SOON (faltam <= 4 h).
        // Como: política de 4 h; agora = prazo - 4 h.
        // Espera: DUE_SOON.
        assertThat(policy.urgency(DEADLINE, before(Duration.ofHours(4)))).isEqualTo(Urgency.DUE_SOON);
    }

    @Test
    void fourHoursAndOneSecondBeforeTheDeadlineIsOnTrack() {
        // Testa: o primeiro instante fora da janela de 4 h.
        // Como: política de 4 h; agora = prazo - 4 h - 1 s.
        // Espera: ON_TRACK.
        assertThat(policy.urgency(DEADLINE, before(Duration.ofHours(4).plusSeconds(1)))).isEqualTo(Urgency.ON_TRACK);
    }

    @Test
    void theDeadlineItselfIsDueSoon() {
        // Testa: decisão do PO, no instante do prazo o ticket ainda não está vencido.
        // Como: agora = prazo.
        // Espera: DUE_SOON.
        assertThat(policy.urgency(DEADLINE, DEADLINE)).isEqualTo(Urgency.DUE_SOON);
    }

    @Test
    void oneSecondAfterTheDeadlineIsOverdue() {
        // Testa: o primeiro instante depois do prazo.
        // Como: agora = prazo + 1 s.
        // Espera: OVERDUE.
        assertThat(policy.urgency(DEADLINE, DEADLINE.plusSeconds(1))).isEqualTo(Urgency.OVERDUE);
    }

    @Test
    void longPastTheDeadlineIsOverdue() {
        // Testa: um ticket vencido há muito continua OVERDUE (não volta a ON_TRACK).
        // Como: agora = prazo + 3 dias.
        // Espera: OVERDUE.
        assertThat(policy.urgency(DEADLINE, DEADLINE.plus(Duration.ofDays(3)))).isEqualTo(Urgency.OVERDUE);
    }

    @Test
    void theWindowFollowsTheConfiguredDuration() {
        // Testa: que as 4 h vêm da configuração (penedomove.maintenance.sla.due-soon).
        // Como: política de 2 h; agora = prazo - 2 h e prazo - 3 h.
        // Espera: DUE_SOON a 2 h e ON_TRACK a 3 h, que com 4 h seria DUE_SOON.
        var twoHours= new UrgencyPolicy(Duration.ofHours(2));

        assertThat(twoHours.urgency(DEADLINE, before(Duration.ofHours(2)))).isEqualTo(Urgency.DUE_SOON);
        assertThat(twoHours.urgency(DEADLINE, before(Duration.ofHours(3)))).isEqualTo(Urgency.ON_TRACK);
    }

    @ParameterizedTest
    @ValueSource(longs= {0, -1})
    void aWindowThatIsNotPositiveIsRefusedAtStartup(long hours) {
        // Testa: uma janela nula ou negativa é recusada na construção.
        // Como: cria UrgencyPolicy com 0 h e com -1 h.
        // Espera: IllegalArgumentException com o nome da propriedade.
        assertThatThrownBy(() -> new UrgencyPolicy(Duration.ofHours(hours)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("penedomove.maintenance.sla.due-soon");
    }

    @Test
    void missingWindowIsRefusedAtStartup() {
        // Testa: a janela é obrigatória.
        // Como: cria UrgencyPolicy com null.
        // Espera: IllegalArgumentException.
        assertThatThrownBy(() -> new UrgencyPolicy(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "PT10H, 600",
        "PT4H, 240",
        "PT1M59S, 1",
        "PT0S, 0",
        "PT-1S, -1",
        "PT-59S, -1",
        "PT-60S, -1",
        "PT-61S, -2",
        "PT-2H, -120"
    })
    void timeLeftIsInWholeMinutesRoundedDown(Duration left, long minutes) {
        // Testa: o formato de timeLeft, em minutos inteiros arredondados para baixo.
        // Como: agora = prazo - left, para tempos positivos, zero e negativos.
        // Espera: os minutos da tabela; qualquer atraso, mesmo de 1 s, dá um valor negativo.
        assertThat(policy.minutesLeft(DEADLINE, DEADLINE.minus(left))).isEqualTo(minutes);
    }
}
