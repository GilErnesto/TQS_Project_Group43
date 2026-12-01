package pt.ua.tqs.penedomove.organisation;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clients")
class ClientController {

    private final ClientRepository repository;

    ClientController(ClientRepository repository) {
        this.repository= repository;
    }

    @GetMapping
    List<Client> clients() {
        return repository.findAll();
    }
}
