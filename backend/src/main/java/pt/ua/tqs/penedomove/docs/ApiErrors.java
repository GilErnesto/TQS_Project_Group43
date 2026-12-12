package pt.ua.tqs.penedomove.docs;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

/**
 * Adds to the OpenAPI document who may call each endpoint and the errors it can answer with. The ones every endpoint
 * shares (an unreadable request, no session, the wrong role) are worked out from its path and parameters; the ones of
 * its own come from {@link DocumentedErrors}.
 */
@Component
class ApiErrors implements OpenApiCustomizer {

    private static final String ERROR_SCHEMA= "Error";
    private static final Set<HttpMethod> WRITES= Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);
    private static final Map<String, String> ROLES= Map.of(
            "/api/user/", "user",
            "/api/client/", "client manager",
            "/api/technician/", "technician",
            "/api/admin/", "admin");

    private final DocumentedErrors documented;

    ApiErrors(DocumentedErrors documented) {
        this.documented= documented;
    }

    @Override
    public void customise(OpenAPI api) {
        api.getComponents().addSchemas(ERROR_SCHEMA, new ObjectSchema()
                .description("Why the request was refused. A value that cannot be read (400) may come without a message.")
                .addProperty("message", new StringSchema().example("The reason the request was refused.")));
        api.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
            var role= roleFor(path);
            var open= role == null && isPublic(method, path);
            operation.setDescription(whoMayCall(role, open));
            errorsOf(method, path, operation, role, open).forEach((status, reasons) -> add(operation, status, reasons));
        }));
    }

    private Map<String, List<String>> errorsOf(HttpMethod method, String path, Operation operation, String role,
            boolean open) {
        var errors= new TreeMap<String, List<String>>();
        if (operation.getRequestBody() != null) {
            put(errors, "400", "The request body is missing, malformed or has invalid fields.");
        }
        if (hasCheckedQueryParameter(operation)) {
            put(errors, "400", "A query parameter is missing or has an invalid value.");
        }
        if (!open) {
            put(errors, "401", "There is no session: log in first.");
        }
        if (role != null) {
            put(errors, "403", "The account does not have the role %s.".formatted(role));
        }
        if (WRITES.contains(method)) {
            // without a session, a missing header is also answered with 401
            put(errors, open ? "401" : "403", "The X-XSRF-TOKEN header is missing or wrong.");
        }
        documented.of(method.name(), path).forEach(error -> put(errors, error.status(), error.reason()));
        return errors;
    }

    private static void put(Map<String, List<String>> errors, String status, String reason) {
        errors.computeIfAbsent(status, key -> new ArrayList<>()).add(reason);
    }

    /** An error the endpoint's own annotations describe is left as they describe it. */
    private static void add(Operation operation, String status, List<String> reasons) {
        if (operation.getResponses() == null) {
            operation.setResponses(new ApiResponses());
        }
        if (operation.getResponses().containsKey(status)) {
            return;
        }
        var text= reasons.size() == 1 ? reasons.getFirst() : "- " + String.join("\n- ", reasons);
        var response= new ApiResponse().description(text);
        if (!"401".equals(status) && !"403".equals(status)) {
            response.content(new Content().addMediaType("application/json",
                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA))));
        }
        operation.getResponses().addApiResponse(status, response);
    }

    private static String roleFor(String path) {
        return ROLES.entrySet().stream()
                .filter(role -> path.startsWith(role.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    /** The endpoints that {@code SecurityConfig} opens to everyone. */
    private static boolean isPublic(HttpMethod method, String path) {
        return path.equals("/api/accounts") || path.equals("/api/auth/login") || path.equals("/api/auth/logout")
                || path.startsWith("/api/auth/password-setup") || method == HttpMethod.GET && path.equals("/api/clients");
    }

    private static String whoMayCall(String role, boolean open) {
        if (open) {
            return "Anyone may call it, without logging in.";
        }
        return role == null ? "Any logged in account may call it." : "Only for the role **%s**.".formatted(role);
    }

    /** Whether a query parameter is required or has a type that its value may not fit. */
    private static boolean hasCheckedQueryParameter(Operation operation) {
        return operation.getParameters() != null && operation.getParameters().stream()
                .filter(parameter -> "query".equals(parameter.getIn()))
                .anyMatch(parameter -> Boolean.TRUE.equals(parameter.getRequired()) || isTyped(parameter));
    }

    private static boolean isTyped(Parameter parameter) {
        var schema= parameter.getSchema();
        if (schema == null) {
            return false;
        }
        return isTyped(schema) || schema.getItems() != null && isTyped(schema.getItems());
    }

    private static boolean isTyped(Schema<?> schema) {
        return schema.getEnum() != null || schema.getFormat() != null || schema.get$ref() != null;
    }
}
