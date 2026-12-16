package pt.ua.tqs.penedomove.booking;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * The days of the week and the local time at which a recurring booking starts (US8.4). The days are kept as a bit mask,
 * Monday being bit 0 and Sunday bit 6, as in {@code recurring_booking.weekdays}. Times are local to the zone, so a
 * booking at 07:30 stays at 07:30 across daylight saving changes.
 */
public record WeeklySchedule(int weekdays, LocalTime time, ZoneId zone) {

    public static final ZoneId LISBON= ZoneId.of("Europe/Lisbon");

    public WeeklySchedule {
        if (weekdays < 1 || weekdays > 127) {
            throw new IllegalArgumentException("At least one day of the week is needed");
        }
    }

    public static WeeklySchedule of(Set<DayOfWeek> days, LocalTime time) {
        var mask= 0;
        for (var day : days) {
            mask|= bit(day);
        }
        return new WeeklySchedule(mask, time, LISBON);
    }

    public Set<DayOfWeek> days() {
        var days= EnumSet.noneOf(DayOfWeek.class);
        for (var day : DayOfWeek.values()) {
            if ((weekdays & bit(day)) != 0) {
                days.add(day);
            }
        }
        return days;
    }

    /** The first start strictly after the given instant. */
    public Instant nextAfter(Instant after) {
        var date= after.atZone(zone).toLocalDate();
        for (var i= 0; i <= 7; i++) {
            var day= date.plusDays(i);
            if ((weekdays & bit(day.getDayOfWeek())) != 0) {
                var start= ZonedDateTime.of(day, time, zone).toInstant();
                if (start.isAfter(after)) {
                    return start;
                }
            }
        }
        throw new IllegalStateException("A weekly schedule always starts within 8 days");
    }

    private static int bit(DayOfWeek day) {
        return 1 << (day.getValue() - 1);
    }
}
