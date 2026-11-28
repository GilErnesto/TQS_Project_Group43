package pt.ua.tqs.penedomove.account;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;

@Component
class RoleChangeLog {

    private final List<RoleChange> changes= new CopyOnWriteArrayList<>();

    void record(RoleChange change) {
        changes.add(change);
    }

    List<RoleChange> all() {
        return List.copyOf(changes);
    }
}
