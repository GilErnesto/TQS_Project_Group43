package pt.ua.tqs.penedomove.maintenance;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pt.ua.tqs.penedomove.persistence.Uuids;

/** Reads the accounts tickets can be assigned to straight from the account table. */
@Repository
class JdbcTechnicians implements Technicians {

    private final JdbcClient jdbc;

    JdbcTechnicians(JdbcClient jdbc) {
        this.jdbc= jdbc;
    }

    @Override
    public Optional<StaffMember> find(String id) {
        return Uuids.parse(id).flatMap(uuid -> jdbc.sql("""
                        SELECT CAST(id AS text) AS id, name, role = 'TECHNICIAN' AS technician, status = 'ACTIVE' AS active
                        FROM account WHERE id = :id""")
                .param("id", uuid)
                .query((rs, row) -> new StaffMember(
                        rs.getString("id"), rs.getString("name"), rs.getBoolean("technician"), rs.getBoolean("active")))
                .optional());
    }

    @Override
    public Optional<StaffMember> findByEmail(String email) {
        return jdbc.sql("""
                        SELECT CAST(id AS text) AS id, name, role = 'TECHNICIAN' AS technician, status = 'ACTIVE' AS active
                        FROM account WHERE lower(email) = lower(:email)""")
                .param("email", email)
                .query((rs, row) -> new StaffMember(
                        rs.getString("id"), rs.getString("name"), rs.getBoolean("technician"), rs.getBoolean("active")))
                .optional();
    }

    @Override
    public List<AccountRef> active() {
        return jdbc.sql("""
                        SELECT CAST(id AS text) AS id, name FROM account
                        WHERE role = 'TECHNICIAN' AND status = 'ACTIVE'
                        ORDER BY name, id""")
                .query((rs, row) -> new AccountRef(rs.getString("id"), rs.getString("name")))
                .list();
    }
}
