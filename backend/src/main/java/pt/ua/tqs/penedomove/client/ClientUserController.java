package pt.ua.tqs.penedomove.client;

import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/client/users")
class ClientUserController {

    private final ClientBackofficeService service;

    ClientUserController(ClientBackofficeService service) {
        this.service= service;
    }

    @GetMapping
    List<UserResponse> users(Authentication manager) {
        return service.users(manager.getName()).stream().map(UserResponse::of).toList();
    }

    @GetMapping("/{id}")
    UserResponse user(@PathVariable String id, Authentication manager) {
        return UserResponse.of(service.user(manager.getName(), id));
    }
}
