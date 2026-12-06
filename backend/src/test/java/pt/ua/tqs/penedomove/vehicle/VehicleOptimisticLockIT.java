package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
class VehicleOptimisticLockIT {

    @Autowired
    private VehicleRepository repository;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private PlatformTransactionManager transactions;

    private void concurrentWriteBy(String code) {
        var other= new TransactionTemplate(transactions);
        other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        other.executeWithoutResult(status -> jdbc.sql(
                "UPDATE vehicle SET battery_percent = 1, version = version + 1 WHERE code = ?").param(code).update());
    }

    @Test
    void aChangeCommittedBetweenReadAndSaveFailsTheSave() {
        // Testa: escrita concorrente feita entre a leitura e a gravação faz falhar a gravação (bloqueio otimista).
        // Como: lê o veículo numa transação; outra (REQUIRES_NEW) põe bateria 1; depois grava o veículo antigo.
        // Espera: ObjectOptimisticLockingFailureException e, na base, a bateria continua 1 da escrita concorrente.
        var code= new Fixtures(jdbc).vehicle();

        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            var read= repository.findById(code).orElseThrow();
            concurrentWriteBy(code);
            repository.save(new Vehicle(code, VehicleState.MAINTENANCE, 50, Instant.now(), read.clientId(), read.type()));
        })).isInstanceOf(ObjectOptimisticLockingFailureException.class);

        assertThat(repository.findById(code).orElseThrow().batteryPercent()).isEqualTo(1);
    }
}
