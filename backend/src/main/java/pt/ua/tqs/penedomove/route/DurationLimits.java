package pt.ua.tqs.penedomove.route;

import java.util.Optional;

interface DurationLimits {

    /** The maximum trip duration in the client's current rules of use, or empty if it has none yet. */
    Optional<Integer> maximumMinutes(String clientId);
}
