package pt.ua.tqs.penedomove.client;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Client: users")
@RestController
@RequestMapping("/api/client/users")
class ClientUserController {

    private final ClientBackofficeService service;

    ClientUserController(ClientBackofficeService service) {
        this.service= service;
    }

    @Operation(summary= "List the users of the organisation")
    @GetMapping
    List<UserResponse> users(Authentication manager) {
        return service.users(manager.getName()).stream().map(UserResponse::of).toList();
    }

    @Operation(summary= "Get one user of the organisation")
    @GetMapping("/{id}")
    UserResponse user(@PathVariable String id, Authentication manager) {
        return UserResponse.of(service.user(manager.getName(), id));
    }
}
