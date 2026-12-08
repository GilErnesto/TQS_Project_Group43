package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record ChargedTrip(
        String id,
        AccountRef user,
        Instant startedAt,
        @Schema(nullable= true) Instant endedAt) {
}
