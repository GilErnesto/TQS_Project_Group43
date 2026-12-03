package pt.ua.tqs.penedomove.vehicle;

import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.HubRepository;
import pt.ua.tqs.penedomove.hub.Location;

/**
 * Other hubs to try when a search finds no vehicle (US1.3): the nearest hubs with available vehicles of the searched
 * type, under the same rules as the search itself (BR1, BR9), never the searched hub.
 */
@Service
class HubSuggestionService {

    private final VehicleSearchService vehicleSearch;
    private final HubRepository hubs;
    private final int maximumSuggestions;

    HubSuggestionService(
            VehicleSearchService vehicleSearch,
            HubRepository hubs,
            @Value("${penedomove.vehicle.suggested-hubs:3}") int maximumSuggestions) {
        this.vehicleSearch= vehicleSearch;
        this.hubs= hubs;
        this.maximumSuggestions= maximumSuggestions;
    }

    /**
     * Distances are measured from the user's location when they gave it, otherwise from the searched hub.
     *
     * @throws UnknownHubException if the searched hub does not exist or was removed
     * @throws InvalidSearchException if there is neither a location nor a hub to measure from
     */
    List<HubAvailability> suggestions(String userEmail, VehicleSearch search) {
        var searchedHub= search.hubCode() == null ? null : hubs.find(search.hubCode().toUpperCase(Locale.ROOT))
                .orElseThrow(UnknownHubException::new);
        var origin= origin(search, searchedHub);
        return vehicleSearch.search(userEmail, new VehicleSearch(null, search.type(), origin)).stream()
                .filter(hub -> searchedHub == null || !hub.hubCode().equalsIgnoreCase(searchedHub.code()))
                .limit(maximumSuggestions)
                .toList();
    }

    private static Location origin(VehicleSearch search, Hub searchedHub) {
        if (search.origin() != null) {
            return search.origin();
        }
        if (searchedHub != null) {
            return searchedHub.location();
        }
        throw new InvalidSearchException("A location or a hub is needed to find the nearest hubs");
    }
}
