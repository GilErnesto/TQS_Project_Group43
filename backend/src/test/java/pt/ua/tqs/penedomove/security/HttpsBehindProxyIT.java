package pt.ua.tqs.penedomove.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment= SpringBootTest.WebEnvironment.RANDOM_PORT)
class HttpsBehindProxyIT {

    @LocalServerPort
    int port;

    private List<String> cookiesSetFor(String forwardedProto) throws Exception {
        var builder= HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/clients"));
        if (forwardedProto != null) {
            builder.header("X-Forwarded-Proto", forwardedProto);
        }
        var response= HttpClient.newHttpClient().send(builder.build(), HttpResponse.BodyHandlers.discarding());
        return response.headers().allValues("Set-Cookie");
    }

    @Test
    void theCsrfCookieIsSecureWhenTheProxyForwardsHttps() throws Exception {
        // Testa: que o cookie XSRF-TOKEN leva o atributo Secure quando o nginx diz que o pedido chegou por HTTPS.
        // Como: faz GET a /api/clients com o cabeçalho X-Forwarded-Proto: https, como o proxy faz, e lê os Set-Cookie.
        // Espera: existe um cookie XSRF-TOKEN com o atributo Secure.
        var cookies= cookiesSetFor("https");

        assertThat(cookies).anyMatch(cookie -> cookie.startsWith("XSRF-TOKEN=") && cookie.contains("Secure"));
    }

    @Test
    void theCsrfCookieStaysPlainOverHttp() throws Exception {
        // Testa: que o desenvolvimento local em HTTP continua a receber o cookie XSRF-TOKEN sem Secure.
        // Como: faz GET a /api/clients sem X-Forwarded-Proto e com X-Forwarded-Proto: http, e lê os Set-Cookie.
        // Espera: nos dois casos o cookie XSRF-TOKEN existe e não tem o atributo Secure.
        assertThat(cookiesSetFor(null)).anyMatch(cookie -> cookie.startsWith("XSRF-TOKEN=") && !cookie.contains("Secure"));
        assertThat(cookiesSetFor("http")).anyMatch(cookie -> cookie.startsWith("XSRF-TOKEN=") && !cookie.contains("Secure"));
    }
}
