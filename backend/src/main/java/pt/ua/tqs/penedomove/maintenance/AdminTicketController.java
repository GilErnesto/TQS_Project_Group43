package pt.ua.tqs.penedomove.maintenance;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.EnumSet;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Admin: maintenance tickets")
@RestController
class AdminTicketController {

    private final TicketBoardService board;
    private final TicketAssignmentService assignments;

    AdminTicketController(TicketBoardService board, TicketAssignmentService assignments) {
        this.board= board;
        this.assignments= assignments;
    }

    @Operation(summary= "List the open tickets of every client, soonest deadline first")
    @GetMapping("/api/admin/tickets")
    List<TicketView> open(
            @Parameter(description= "Only tickets with one of these urgencies, comma separated; all when absent")
            @RequestParam(required= false) List<Urgency> urgency) {
        return board.open(urgency == null || urgency.isEmpty() ? EnumSet.noneOf(Urgency.class) : EnumSet.copyOf(urgency));
    }

    @Operation(summary= "Reassign a ticket to another technician")
    @PutMapping("/api/admin/tickets/{id}/assignee")
    TicketView reassign(@PathVariable String id, @RequestBody AssignTicketRequest request, Authentication admin) {
        assignments.assign(id, request.technicianId(), admin.getName());
        return board.view(id);
    }

    @Operation(summary= "List the changes of a ticket's technician, oldest first")
    @GetMapping("/api/admin/tickets/{id}/assignments")
    List<TicketAssignment> history(@PathVariable String id) {
        return assignments.history(id);
    }

    @Operation(summary= "List the active technicians a ticket can be assigned to")
    @GetMapping("/api/admin/technicians")
    List<AccountRef> technicians() {
        return assignments.technicians();
    }
}
