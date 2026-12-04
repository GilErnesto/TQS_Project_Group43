package pt.ua.tqs.penedomove.organisation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Registration")
@RestController
@RequestMapping("/api/clients")
class ClientController {

    private final ClientRepository repository;

    ClientController(ClientRepository repository) {
        this.repository= repository;
    }

    @Operation(summary= "List clients available for resident requests")
    @GetMapping
    List<Client> clients() {
        return repository.findAll();
    }
}
