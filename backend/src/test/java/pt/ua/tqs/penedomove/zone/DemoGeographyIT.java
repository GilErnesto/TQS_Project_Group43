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
    void threeMoreDemoHubsExistInsideTheSameZone() {
        // Testa: os hubs demo HUB-03, HUB-04 e HUB-05 existem na Demo Municipality e ficam dentro da zona demo.
        // Como: base de dados real com as migrações; lê nome e capacidade e faz ST_Within contra as zonas ativas.
        // Espera: os três hubs têm 20 lugares, os nomes das aldeias e estão dentro da zona de Vila Pouca de Aguiar.
        var hubs= jdbc.sql("""
                SELECT h.code || ' ' || h.name || ' ' || h.capacity || ' ' || bool_or(ST_Within(h.location, z.area))
                FROM hub h JOIN restricted_zone z ON z.client_id = h.client_id AND z.removed_at IS NULL
                WHERE h.code IN ('HUB-03', 'HUB-04', 'HUB-05') AND h.client_id = '11111111-1111-1111-1111-111111111111'
                GROUP BY h.code, h.name, h.capacity ORDER BY h.code
                """).query(String.class).list();

        assertThat(hubs).containsExactly(
                "HUB-03 Bornes de Aguiar 20 true",
                "HUB-04 Sabroso de Aguiar 20 true",
                "HUB-05 Soutelo de Aguiar 20 true");
    }

    @Test
    void fiftyDemoVehiclesAreSpreadTenPerHub() {
        // Testa: os 50 veículos demo estão repartidos igualmente pelos cinco hubs demo.
        // Como: base de dados real com as migrações; conta os veículos EB-001 a EB-050 por hub.
        // Espera: dez veículos em cada um de HUB-01 a HUB-05.
        var perHub= jdbc.sql("""
                SELECT h.code || ' ' || count(*) FROM vehicle v JOIN hub h ON h.id = v.hub_id
                WHERE v.code IN (SELECT 'EB-' || lpad(n::text, 3, '0') FROM generate_series(1, 50) AS n)
                GROUP BY h.code ORDER BY h.code
                """).query(String.class).list();

        assertThat(perHub).containsExactly("HUB-01 10", "HUB-02 10", "HUB-03 10", "HUB-04 10", "HUB-05 10");
    }

    @Test
    void eachDemoVehicleIsAtTheHubOfItsNumber() {
        // Testa: o simulador e a base de dados concordam no hub de cada veículo demo (número menos um, módulo cinco).
        // Como: base de dados real; lê o hub de seis veículos em pontos diferentes da sequência.
        // Espera: EB-001 no HUB-01, EB-002 no HUB-02, até EB-005 no HUB-05, EB-006 outra vez no HUB-01 e EB-050 no HUB-05.
        var placed= jdbc.sql("""
                SELECT v.code || ' ' || h.code FROM vehicle v JOIN hub h ON h.id = v.hub_id
                WHERE v.code IN ('EB-001', 'EB-002', 'EB-003', 'EB-004', 'EB-005', 'EB-006', 'EB-050') ORDER BY v.code
                """).query(String.class).list();

        assertThat(placed).containsExactly("EB-001 HUB-01", "EB-002 HUB-02", "EB-003 HUB-03", "EB-004 HUB-04",
                "EB-005 HUB-05", "EB-006 HUB-01", "EB-050 HUB-05");
    }
}
