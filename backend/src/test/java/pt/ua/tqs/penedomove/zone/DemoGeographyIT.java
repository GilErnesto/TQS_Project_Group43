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

    @Test
    void secondDemoHubIsAtPedrasSalgadasInsideTheSameZone() {
        // Testa: o segundo hub demo, HUB-02, existe na Demo Municipality e fica dentro da zona demo.
        // Como: base de dados real com as migrações; lê o hub e faz ST_Within contra as zonas ativas do cliente.
        // Espera: HUB-02 chama-se Pedras Salgadas, tem 30 lugares e está dentro da zona de Vila Pouca de Aguiar.
        var hub= jdbc.sql("""
                SELECT h.name, h.capacity, bool_or(ST_Within(h.location, z.area)) AS inside
                FROM hub h JOIN restricted_zone z ON z.client_id = h.client_id AND z.removed_at IS NULL
                WHERE h.code = 'HUB-02' AND h.client_id = '11111111-1111-1111-1111-111111111111'
                GROUP BY h.name, h.capacity
                """).query((rs, row) -> new Object[] {rs.getString("name"), rs.getInt("capacity"), rs.getBoolean("inside")})
                .single();

        assertThat(hub).containsExactly("Pedras Salgadas", 30, true);
    }

    @Test
    void everyFourthDemoVehicleStartsAtTheSecondHub() {
        // Testa: os veículos que o simulador estaciona no HUB-02 já começam lá.
        // Como: base de dados real; conta os veículos demo EB-004, EB-008, ... e o hub de cada um.
        // Espera: os 12 veículos múltiplos de 4 estão no HUB-02; o EB-001 continua no HUB-01.
        var atSecond= jdbc.sql("""
                SELECT count(*) FROM vehicle v JOIN hub h ON h.id = v.hub_id
                WHERE h.code = 'HUB-02' AND v.code IN (
                    SELECT 'EB-' || lpad(n::text, 3, '0') FROM generate_series(4, 48, 4) AS n)
                """).query(Integer.class).single();
        var first= jdbc.sql("SELECT h.code FROM vehicle v JOIN hub h ON h.id = v.hub_id WHERE v.code = 'EB-001'")
                .query(String.class).single();

        assertThat(atSecond).isEqualTo(12);
        assertThat(first).isEqualTo("HUB-01");
    }
}
