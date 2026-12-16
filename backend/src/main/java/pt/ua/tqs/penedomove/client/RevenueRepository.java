package pt.ua.tqs.penedomove.client;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface RevenueRepository {

    /** The revenue recorded for the client from {@code start} until before {@code end}, refunds left out. */
    Optional<ClientRevenue.Paid> paid(String clientId, Instant start, Instant end);

    /** The trips and no-show fees of the client's vehicles charged in that time and not paid, oldest first. */
    List<ClientRevenue.UnpaidCharge> unpaid(String clientId, Instant start, Instant end);
}
