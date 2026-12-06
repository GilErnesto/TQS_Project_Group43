package pt.ua.tqs.penedomove.hub;

import java.util.List;

public interface HubChangeRepository {

    void add(HubChange change);

    List<HubChange> list(String hubCode);
}
