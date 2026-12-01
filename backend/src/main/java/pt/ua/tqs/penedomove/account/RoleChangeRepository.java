package pt.ua.tqs.penedomove.account;

import java.util.List;

interface RoleChangeRepository {

    void record(RoleChange change);

    List<RoleChange> all();
}
