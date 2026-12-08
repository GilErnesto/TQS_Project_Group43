package pt.ua.tqs.penedomove.maintenance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@Transactional
class JdbcTechniciansIT {

    @Autowired
    private JdbcTechnicians technicians;

    @Autowired
    private JdbcClient jdbc;

    private Fixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures= new Fixtures(jdbc);
    }

    @Test
    void anActiveTechnicianIsATechnicianAndActive() {
        // Testa: find de um técnico ativo.
        // Como: conta TECHNICIAN ACTIVE "Ana".
        // Espera: StaffMember com o id, o nome, técnico e ativo.
        var ana= fixtures.staff("Ana", "TECHNICIAN", "ACTIVE");

        assertThat(technicians.find(ana.id())).contains(new StaffMember(ana.id(), "Ana", true, true));
    }

    @Test
    void otherRolesAreNotTechnicians() {
        // Testa: find de contas ativas que não são técnicos.
        // Como: um ADMIN, um USER e um CLIENT_MANAGER ativos.
        // Espera: os três com technician = false.
        for (var role : new String[] {"ADMIN", "USER", "CLIENT_MANAGER"}) {
            var account= fixtures.staff("Other", role, "ACTIVE");
            assertThat(technicians.find(account.id())).as(role).get().extracting(StaffMember::technician).isEqualTo(false);
        }
    }

    @Test
    void deactivatedOrPendingTechniciansAreNotActive() {
        // Testa: só o estado ACTIVE conta como ativo.
        // Como: técnicos DEACTIVATED e PENDING_PASSWORD.
        // Espera: os dois com active = false.
        var off= fixtures.staff("Carla", "TECHNICIAN", "DEACTIVATED");
        var pending= fixtures.staff("Diana", "TECHNICIAN", "PENDING_PASSWORD");

        assertThat(technicians.find(off.id())).contains(new StaffMember(off.id(), "Carla", true, false));
        assertThat(technicians.find(pending.id())).contains(new StaffMember(pending.id(), "Diana", true, false));
    }

    @Test
    void unknownOrMalformedIdIsEmpty() {
        // Testa: find com id que não existe ou não é UUID.
        // Como: um UUID novo e "not-a-uuid".
        // Espera: vazio nos dois, sem erro de SQL.
        assertThat(technicians.find(UUID.randomUUID().toString())).isEmpty();
        assertThat(technicians.find("not-a-uuid")).isEmpty();
    }

    @Test
    void activeListsOnlyActiveTechniciansByName() {
        // Testa: a lista de técnicos para o ecrã de reatribuição.
        // Como: técnicos ativos "Zé" e "Ana", um técnico desativado e um admin ativo.
        // Espera: a Ana e o Zé, por nome; nem o desativado nem o admin.
        var ze= fixtures.staff("Zé " + UUID.randomUUID(), "TECHNICIAN", "ACTIVE");
        var ana= fixtures.staff("Ana " + UUID.randomUUID(), "TECHNICIAN", "ACTIVE");
        var off= fixtures.staff("Carla", "TECHNICIAN", "DEACTIVATED");
        var admin= fixtures.staff("Rui", "ADMIN", "ACTIVE");

        var listed= technicians.active();

        assertThat(listed).extracting(AccountRef::id).doesNotContain(off.id(), admin.id());
        assertThat(listed.stream().filter(t -> t.id().equals(ana.id()) || t.id().equals(ze.id())).toList())
                .containsExactly(new AccountRef(ana.id(), ana.name()), new AccountRef(ze.id(), ze.name()));
    }
}
