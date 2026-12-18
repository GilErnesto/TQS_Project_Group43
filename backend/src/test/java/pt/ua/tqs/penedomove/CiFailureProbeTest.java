package pt.ua.tqs.penedomove;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

class CiFailureProbeTest {

    // Testa: que uma corrida de CI vermelha em dev abre uma issue ci-failure.
    // Como: o teste falha de propósito, para o workflow notify.yml reagir ao push.
    // Espera: o teste falha, a run falha e a issue aparece. Depois remove-se o ficheiro.
    @Test
    void failsOnPurposeToProveTheFailureNotification() {
        fail("Deliberate failure to prove notify.yml opens a ci-failure issue");
    }
}
