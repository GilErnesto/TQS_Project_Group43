package pt.ua.tqs.penedomove.account;

import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import pt.ua.tqs.penedomove.resident.ResidentRequestExistsException;
import pt.ua.tqs.penedomove.resident.UnknownClientException;
import org.springframework.http.converter.HttpMessageNotReadableException;

@RestControllerAdvice(assignableTypes= {
    AccountController.class, AuthController.class, RoleChangeController.class, ProfileResidentController.class,
    AccountAdminController.class, PasswordSetupController.class})
class AccountExceptionHandler {

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Map<String, String>> badCredentials(AuthenticationException e) {
        return respond(HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }

    @ExceptionHandler(InvalidStaffAccountException.class)
    ResponseEntity<Map<String, String>> invalidStaffAccount(InvalidStaffAccountException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(SelfDeactivationException.class)
    ResponseEntity<Map<String, String>> selfDeactivation(SelfDeactivationException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(SelfRoleChangeException.class)
    ResponseEntity<Map<String, String>> selfRoleChange(SelfRoleChangeException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(PasswordSetupTokenNotFoundException.class)
    ResponseEntity<Map<String, String>> unknownSetupLink(PasswordSetupTokenNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(PasswordSetupTokenExpiredException.class)
    ResponseEntity<Map<String, String>> expiredSetupLink(PasswordSetupTokenExpiredException e) {
        return respond(HttpStatus.GONE, e.getMessage());
    }

    @ExceptionHandler(UnknownClientException.class)
    ResponseEntity<Map<String, String>> unknownClient(UnknownClientException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(ResidentRequestExistsException.class)
    ResponseEntity<Map<String, String>> residentRequestExists(ResidentRequestExistsException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(AccountNotFoundException.class)
    ResponseEntity<Map<String, String>> accountNotFound(AccountNotFoundException e) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    ResponseEntity<Map<String, String>> emailAlreadyRegistered(EmailAlreadyRegisteredException e) {
        return respond(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(WeakPasswordException.class)
    ResponseEntity<Map<String, String>> weakPassword(WeakPasswordException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(PasswordTooLongException.class)
    ResponseEntity<Map<String, String>> passwordTooLong(PasswordTooLongException e) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException e) {
        var message= e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return respond(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unreadable(HttpMessageNotReadableException e) {
        return respond(HttpStatus.BAD_REQUEST, "The request body is missing or malformed");
    }

    private static ResponseEntity<Map<String, String>> respond(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
