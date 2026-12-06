package pt.ua.tqs.penedomove.booking;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The logged in user's booking (US8.1, US8.3). */
@Tag(name= "User: bookings")
@RestController
@RequestMapping("/api/user/bookings")
class BookingController {

    private final BookingService service;

    BookingController(BookingService service) {
        this.service= service;
    }

    @Operation(summary= "Book an available vehicle at its hub, now or up to 24 hours ahead; it is held until 20 minutes after the start")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BookingResponse book(@RequestBody BookingRequest request, Authentication user) {
        return BookingResponse.of(service.book(user.getName(), request.vehicleCode(), request.startAt()));
    }

    @Operation(summary= "Show my active booking")
    @GetMapping("/current")
    BookingResponse current(Authentication user) {
        return service.current(user.getName())
                .map(BookingResponse::of)
                .orElseThrow(() -> BookingException.notFound("You have no active booking."));
    }

    @Operation(summary= "Cancel my booking; free up to 15 minutes before its start, the no-show fee after that")
    @DeleteMapping("/current")
    Cancellation cancel(Authentication user) {
        return service.cancel(user.getName());
    }
}
