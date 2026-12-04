package pt.ua.tqs.penedomove.docs;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

    @Bean
    OpenAPI penedoMoveApi() {
        return new OpenAPI().info(new Info()
                .title("PenedoMove API")
                .version("1.0")
                .description("Light-mobility fleet-as-a-service platform. Authentication uses a session cookie and "
                        + "the X-XSRF-TOKEN header on every write."));
    }
}
