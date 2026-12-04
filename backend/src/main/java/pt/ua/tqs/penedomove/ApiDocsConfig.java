package pt.ua.tqs.penedomove;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class ApiDocsConfig {

    @Bean
    OpenAPI penedoMoveOpenApi() {
        return new OpenAPI().info(new Info()
                .title("PenedoMove API")
                .version("v1")
                .description("REST API of the PenedoMove platform. Sign in with POST /api/auth/login: the session "
                        + "cookie authenticates later requests. Requests that change data must send the XSRF-TOKEN "
                        + "cookie value in the X-XSRF-TOKEN header. Paths are grouped by role: /api/user, "
                        + "/api/client, /api/technician and /api/admin."));
    }
}
