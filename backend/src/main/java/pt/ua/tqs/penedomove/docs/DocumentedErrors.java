package pt.ua.tqs.penedomove.docs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** The errors of each endpoint's own, as written in {@code api-errors.txt}. */
@Component
class DocumentedErrors {

    private static final String FILE= "api-errors.txt";

    private final Map<String, List<Reason>> errors;

    /** One case in which an endpoint answers with an error status. */
    record Reason(String status, String reason) {
    }

    DocumentedErrors() {
        this.errors= parse(read());
    }

    List<Reason> of(String method, String path) {
        return errors.getOrDefault(method + " " + path, List.of());
    }

    /** The endpoints described, each as its method and path. */
    Set<String> endpoints() {
        return errors.keySet();
    }

    private static Map<String, List<Reason>> parse(String text) {
        var parsed= new LinkedHashMap<String, List<Reason>>();
        List<Reason> current= new ArrayList<>();
        for (var line : text.lines().map(String::strip).toList()) {
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (Character.isDigit(line.charAt(0))) {
                var space= line.indexOf(' ');
                current.add(new Reason(line.substring(0, space), line.substring(space + 1)));
            } else {
                current= parsed.computeIfAbsent(line, key -> new ArrayList<>());
            }
        }
        return parsed;
    }

    private static String read() {
        try {
            return new ClassPathResource(FILE).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
