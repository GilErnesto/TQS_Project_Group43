package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.EnumSet;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Technician: open tickets")
@RestController
@RequestMapping("/api/technician/tickets")
class TechnicianTicketController {

    private final TicketBoardService board;
    private final TicketAssignmentService assignments;
    private final TicketClosingService closing;

    TechnicianTicketController(
            TicketBoardService board, TicketAssignmentService assignments, TicketClosingService closing) {
        this.board= board;
        this.assignments= assignments;
        this.closing= closing;
    }

    @Operation(summary= "List the open tickets of every client, soonest deadline first")
    @GetMapping
    List<TicketView> open() {
        return board.open(EnumSet.noneOf(Urgency.class));
    }

    @Operation(summary= "Take an open ticket that nobody works on yet")
    @PostMapping("/{id}/assign-to-me")
    TicketView take(@PathVariable String id, Authentication technician) {
        assignments.take(id, technician.getName());
        return board.view(id);
    }

    @Operation(summary= "Close the ticket I am working on after the repair")
    @PostMapping("/{id}/close")
    ClosedTicket close(@PathVariable String id, @RequestBody CloseTicketRequest request, Authentication technician) {
        return closing.close(id, technician.getName(), request);
    }
}
