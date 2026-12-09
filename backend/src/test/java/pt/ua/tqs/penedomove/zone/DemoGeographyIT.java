package pt.ua.tqs.penedomove.zone;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class DemoGeographyIT {

    @Autowired
    private JdbcClient jdbc;

    @Test
    void demoHubLiesInsideTheDemoClientZone() {
        // Testa: o hub demo HUB-01 fica dentro da zona demo da Demo Municipality.
        // Como: base de dados real com as migrações; ST_Within entre o hub e as zonas ativas do mesmo cliente.
        // Espera: o HUB-01 está dentro da zona de Vila Pouca de Aguiar, para que as viagens demo não gerem alertas.
        var inside= jdbc.sql("""
                SELECT bool_or(ST_Within(h.location, z.area))
                FROM hub h JOIN restricted_zone z ON z.client_id = h.client_id AND z.removed_at IS NULL
                WHERE h.code = 'HUB-01'
                """).query(Boolean.class).single();

        assertThat(inside).isTrue();
    }
}
