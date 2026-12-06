package pt.ua.tqs.penedomove.resident;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class ResidentRequestAlreadyDecidedException extends RuntimeException {
}
