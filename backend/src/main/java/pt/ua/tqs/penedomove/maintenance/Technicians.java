package pt.ua.tqs.penedomove.maintenance;

import java.util.List;
import java.util.Optional;

/** The accounts tickets can be assigned to. */
interface Technicians {

    /** The account with this id, whatever its role and status; empty if there is none or the id is malformed. */
    Optional<StaffMember> find(String id);

    Optional<StaffMember> findByEmail(String email);

    /** The active technicians, by name. */
    List<AccountRef> active();
}
