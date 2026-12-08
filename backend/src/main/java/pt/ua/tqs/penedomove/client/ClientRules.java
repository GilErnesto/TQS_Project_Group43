package pt.ua.tqs.penedomove.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

/**
 * A client's rules for using its vehicles (US8.6): the maximum trip duration, the overtime rate, the no-show fee, and
 * which vehicle types each user profile may use with their price per minute. A type and profile without a rate may not
 * be used.
 */
public record ClientRules(
        Instant validFrom,
        int maxDurationMinutes,
        BigDecimal overtimeRatePerMinute,
        BigDecimal noShowFee,
        List<Rate> rates) {

    public record Rate(VehicleType vehicleType, UserProfile userProfile, BigDecimal pricePerMinute) {
    }
}
