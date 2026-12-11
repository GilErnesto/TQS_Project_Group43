package pt.ua.tqs.penedomove.docs;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

    @Bean
    OpenAPI penedoMoveApi() {
        return new OpenAPI().info(new Info()
                .title("PenedoMove API")
                .version("1.0")
                .description("""
                        Light-mobility fleet-as-a-service platform.

                        **Trying it out:** run `POST /api/auth/login` first. The browser keeps the session cookie, so \
                        the other requests on this page are then made as that account, with the roles it has. This page \
                        sends the `X-XSRF-TOKEN` header that every write needs.

                        **Errors:** open an endpoint to see the errors it can answer with and why. Refused requests \
                        answer with `{"message": "..."}`.
                        """))
                .path("/api/auth/logout", new PathItem().post(new Operation()
                        .addTagsItem("Authentication")
                        .summary("Log out and close the session")
                        .responses(new ApiResponses().addApiResponse("200", new ApiResponse().description("OK")))));
    }
}
