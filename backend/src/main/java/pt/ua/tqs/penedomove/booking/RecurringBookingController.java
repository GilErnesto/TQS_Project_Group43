package pt.ua.tqs.penedomove.booking;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The logged in user's recurring bookings (US8.4). */
@Tag(name= "User: recurring bookings")
@RestController
@RequestMapping("/api/user/recurring-bookings")
class RecurringBookingController {

    private final RecurringBookingService service;

    RecurringBookingController(RecurringBookingService service) {
        this.service= service;
    }

    @Operation(summary= "Set up a recurring booking: each one is made 24 hours before its start, with my consent")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RecurringBookingResponse create(@RequestBody RecurringBookingRequest request, Authentication user) {
        return answer(service.create(user.getName(), request.hubCode(), request.vehicleType(), request.days(),
                request.time(), Boolean.TRUE.equals(request.consent())));
    }

    @Operation(summary= "List my recurring bookings")
    @GetMapping
    List<RecurringBookingResponse> list(Authentication user) {
        return service.listOf(user.getName()).stream().map(this::answer).toList();
    }

    @Operation(summary= "Pause a recurring booking: no bookings are made until it is resumed")
    @PostMapping("/{id}/pause")
    RecurringBookingResponse pause(@PathVariable String id, Authentication user) {
        return answer(service.pause(user.getName(), id));
    }

    @Operation(summary= "Resume a paused recurring booking, from its next start")
    @PostMapping("/{id}/resume")
    RecurringBookingResponse resume(@PathVariable String id, Authentication user) {
        return answer(service.resume(user.getName(), id));
    }

    @Operation(summary= "Delete a recurring booking; a booking it already made is kept")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id, Authentication user) {
        service.delete(user.getName(), id);
    }

    private RecurringBookingResponse answer(RecurringBooking booking) {
        return RecurringBookingResponse.of(booking, service.nextStart(booking));
    }
}
