package pt.ua.tqs.penedomove.booking;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The logged in user's trip (US8.2, US8.3). */
@Tag(name= "User: trips")
@RestController
@RequestMapping("/api/user/trips")
class TripController {

    private final TripService service;

    TripController(TripService service) {
        this.service= service;
    }

    @Operation(summary= "Start the trip of my booking at the hub where the vehicle is, or, without a booking, use an available vehicle now")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TripResponse start(@RequestBody TripRequest request, Authentication user) {
        return TripResponse.of(service.start(user.getName(), request.hubCode(), request.vehicleCode()));
    }

    @Operation(summary= "List my ended trips of a month (YYYY-MM, Lisbon time, the current month by default) with the totals")
    @GetMapping
    TripMonth history(@RequestParam(required= false) String month, Authentication user) {
        return service.history(user.getName(), month == null ? null : monthOf(month));
    }

    private static YearMonth monthOf(String month) {
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw BookingException.invalid("The month must be written as YYYY-MM.");
        }
    }

    @Operation(summary= "Show my trip in progress, with the last reported position of the vehicle")
    @GetMapping("/current")
    TripResponse current(Authentication user) {
        return service.current(user.getName())
                .map(trip -> TripResponse.of(trip, service.vehiclePosition(trip).orElse(null)))
                .orElseThrow(() -> BookingException.notFound("You have no trip in progress."));
    }

    @Operation(summary= "End my trip at a hub with free space; answers the receipt with the final charge")
    @PostMapping("/current/end")
    TripResponse end(@RequestBody TripRequest request, Authentication user) {
        return TripResponse.of(service.end(user.getName(), request.hubCode()));
    }
}
