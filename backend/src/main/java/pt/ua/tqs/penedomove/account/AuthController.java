package pt.ua.tqs.penedomove.account;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name= "Authentication")
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final SecurityContextRepository contextRepository= new HttpSessionSecurityContextRepository();
    private final AuthenticationManager authenticationManager;
    private final AccountRepository accounts;

    AuthController(AuthenticationManager authenticationManager, AccountRepository accounts) {
        this.authenticationManager= authenticationManager;
        this.accounts= accounts;
    }

    @Operation(summary= "Log in and open a session")
    @PostMapping("/login")
    AccountResponse login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        var authentication= authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.password()));
        if (httpRequest.getSession(false) != null) {
            httpRequest.changeSessionId();
        }
        var context= SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        contextRepository.saveContext(context, httpRequest, httpResponse);
        return AccountResponse.of(accounts.findByEmail(authentication.getName()).orElseThrow());
    }

    @Operation(summary= "Show the account of the open session")
    @GetMapping("/me")
    AccountResponse me(Authentication user) {
        return AccountResponse.of(accounts.findByEmail(user.getName()).orElseThrow());
    }
}
