package pt.ua.tqs.penedomove;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment= SpringBootTest.WebEnvironment.RANDOM_PORT)
class HealthEndpointIT {

    @LocalServerPort
    int port;

    @Test
    void healthEndpointReportsUp() throws Exception {
        // Testa: que o endpoint /actuator/health responde UP numa aplicação arrancada numa porta aleatória.
        // Como: faz GET a /actuator/health com o HttpClient do JDK, na porta local atribuída pelo Spring.
        // Espera: código HTTP 200 e corpo com "status":"UP".
        var request= HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health")).build();

        var response= HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }
}
