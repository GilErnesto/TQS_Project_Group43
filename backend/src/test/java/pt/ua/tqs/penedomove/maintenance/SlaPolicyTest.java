package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SlaPolicyTest {

    private static final Instant OPENED= Instant.parse("2026-12-01T10:00:00Z");

    private final SlaPolicy policy= new SlaPolicy(Duration.ofHours(24), Duration.ofHours(72));

    @Test
    void blockingFaultIsDue24HoursAfterOpening() {
        // Testa: o prazo de SLA de um ticket BLOCKING (veículo que não pode ser usado).
        // Como: SlaPolicy com 24 h para BLOCKING e 72 h para MINOR; ticket aberto a 2026-12-01T10:00Z.
        // Espera: prazo a 2026-12-02T10:00Z, ou seja, 24 h depois.
        assertThat(policy.deadline(Severity.BLOCKING, OPENED)).isEqualTo(Instant.parse("2026-12-02T10:00:00Z"));
    }

    @Test
    void minorFaultIsDue72HoursAfterOpening() {
        // Testa: o prazo de SLA de um ticket MINOR.
        // Como: SlaPolicy com 24 h para BLOCKING e 72 h para MINOR; ticket aberto a 2026-12-01T10:00Z.
        // Espera: prazo a 2026-12-04T10:00Z, ou seja, 72 h depois.
        assertThat(policy.deadline(Severity.MINOR, OPENED)).isEqualTo(Instant.parse("2026-12-04T10:00:00Z"));
    }

    @Test
    void deadlinesFollowTheConfiguredDurations() {
        // Testa: que os prazos vêm da configuração e não estão fixos no código.
        // Como: SlaPolicy com 4 h para BLOCKING e 30 min para MINOR.
        // Espera: prazos a OPENED + 4 h e a OPENED + 30 min.
        var configured= new SlaPolicy(Duration.ofHours(4), Duration.ofMinutes(30));

        assertThat(configured.deadline(Severity.BLOCKING, OPENED)).isEqualTo(OPENED.plus(Duration.ofHours(4)));
        assertThat(configured.deadline(Severity.MINOR, OPENED)).isEqualTo(OPENED.plus(Duration.ofMinutes(30)));
    }

    @ParameterizedTest
    @ValueSource(longs= {0, -1})
    void aDurationThatIsNotPositiveIsRefusedAtStartup(long hours) {
        // Testa: que uma duração de SLA nula ou negativa é recusada logo na construção.
        // Como: cria SlaPolicy com essa duração em BLOCKING e depois em MINOR.
        // Espera: IllegalArgumentException nos dois casos.
        assertThatThrownBy(() -> new SlaPolicy(Duration.ofHours(hours), Duration.ofHours(72)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SlaPolicy(Duration.ofHours(24), Duration.ofHours(hours)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
