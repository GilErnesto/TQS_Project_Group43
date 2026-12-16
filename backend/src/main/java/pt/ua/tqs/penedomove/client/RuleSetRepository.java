package pt.ua.tqs.penedomove.client;

import java.time.Instant;
import java.util.Optional;

interface RuleSetRepository {

    Optional<ClientRules> current(String clientId);

    /** Locks the client's current rule set until the end of the transaction, and gives its id. */
    Optional<String> lockCurrent(String clientId);

    void close(String ruleSetId, Instant at);

    /** Adds the client's new current rule set, valid from {@code rules.validFrom()}. */
    void add(String clientId, ClientRules rules, String createdBy);
}
