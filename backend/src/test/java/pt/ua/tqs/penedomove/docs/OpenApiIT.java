package pt.ua.tqs.penedomove.docs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
class OpenApiIT {

    private static final String[] HTTP_METHODS= {"get", "post", "put", "delete", "patch"};

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DocumentedErrors documented;

    private JsonNode docs;

    @BeforeEach
    void loadDocs() throws Exception {
        var body= mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        docs= JsonMapper.builder().build().readTree(body);
    }

    @Test
    void documentationIsPublicWithoutLogin() throws Exception {
        // Testa: que a documentação OpenAPI e o Swagger UI abrem sem sessão.
        // Como: pedidos GET sem utilizador autenticado a /v3/api-docs e /swagger-ui/index.html.
        // Espera: 200 nos dois, em vez de 401 do filtro de segurança.
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void documentationDescribesThePenedoMoveApi() {
        // Testa: que o documento identifica o produto.
        // Como: lê info.title do JSON de /v3/api-docs.
        // Espera: título "PenedoMove API".
        assertThat(docs.path("info").path("title").asString()).isEqualTo("PenedoMove API");
    }

    @Test
    void documentationListsEndpointsOfEveryArea() {
        // Testa: que os controllers de todas as áreas entram na documentação.
        // Como: procura um caminho conhecido de cada área em paths do JSON.
        // Espera: todos presentes, públicos, user, client, technician e admin.
        var paths= docs.path("paths");

        assertThat(paths.has("/api/auth/login")).isTrue();
        assertThat(paths.has("/api/user/notifications")).isTrue();
        assertThat(paths.has("/api/client/kpis")).isTrue();
        assertThat(paths.has("/api/technician/alerts")).isTrue();
        assertThat(paths.has("/api/admin/vehicles")).isTrue();
        assertThat(paths.has("/api/admin/hubs/{code}")).isTrue();
    }

    @Test
    void everyOperationHasASummary() {
        // Testa: que nenhum endpoint fica sem descrição na documentação.
        // Como: percorre todas as operações de paths e junta as que não têm summary.
        // Espera: lista vazia, ou seja, cada operação tem um summary não vazio.
        var missing= new ArrayList<String>();
        for (var path : docs.path("paths").propertyNames()) {
            for (var method : HTTP_METHODS) {
                var operation= docs.path("paths").path(path).path(method);
                if (!operation.isMissingNode() && operation.path("summary").asString().isBlank()) {
                    missing.add(method.toUpperCase() + " " + path);
                }
            }
        }

        assertThat(missing).isEmpty();
    }

    @Test
    void everyControllerIsGroupedUnderATag() {
        // Testa: que as operações aparecem agrupadas por controller no Swagger UI.
        // Como: percorre as operações e junta as que não têm nenhuma tag.
        // Espera: lista vazia, cada operação tem pelo menos uma tag.
        var untagged= new ArrayList<String>();
        for (var path : docs.path("paths").propertyNames()) {
            for (var method : HTTP_METHODS) {
                var operation= docs.path("paths").path(path).path(method);
                if (!operation.isMissingNode() && operation.path("tags").isEmpty()) {
                    untagged.add(method.toUpperCase() + " " + path);
                }
            }
        }

        assertThat(untagged).isEmpty();
    }

    private List<String> errorsOf(String method, String path) {
        return docs.path("paths").path(path).path(method).path("responses").propertyNames().stream()
                .filter(status -> status.startsWith("4"))
                .sorted()
                .toList();
    }

    private String reason(String method, String path, String status) {
        return docs.path("paths").path(path).path(method).path("responses").path(status).path("description").asString();
    }

    @Test
    void anEndpointListsTheErrorsItCanAnswerWith() {
        // Testa: que a documentação diz os erros de cada pedido e porquê.
        // Como: lê as respostas de um GET de um utilizador, de um GET com parâmetros e de um POST.
        // Espera: os erros de cada um, com a razão e o formato da mensagem.
        assertThat(errorsOf("get", "/api/user/bookings/current")).containsExactly("401", "403", "404");
        assertThat(reason("get", "/api/user/bookings/current", "404")).isEqualTo("The user has no active booking.");
        assertThat(errorsOf("get", "/api/user/routes/fastest")).containsExactly("400", "401", "403", "404", "409");
        assertThat(errorsOf("post", "/api/user/bookings")).containsExactly("400", "401", "403", "404", "409");
        assertThat(docs.path("paths").path("/api/user/bookings/current").path("get").path("responses").path("404")
                .path("content").path("application/json").path("schema").path("$ref").asString())
                .isEqualTo("#/components/schemas/Error");
        assertThat(docs.path("components").path("schemas").path("Error").path("properties").has("message")).isTrue();
    }

    @Test
    void theRefundAndTheRevenueListTheirOwnErrors() {
        // Testa: os erros próprios do reembolso (US4.4) e da receita mensal (US8.7).
        // Como: lê as respostas do POST do reembolso e do GET da receita.
        // Espera: 404 e 409 no reembolso, e o 400 do mês inválido na receita.
        assertThat(errorsOf("post", "/api/admin/charges/{id}/refund")).containsExactly("401", "403", "404", "409");
        assertThat(reason("post", "/api/admin/charges/{id}/refund", "404")).isEqualTo("The charge does not exist.");
        assertThat(errorsOf("get", "/api/client/revenue")).containsExactly("400", "401", "403");
        assertThat(reason("get", "/api/client/revenue", "400"))
                .isEqualTo("The month is not a valid month in the format yyyy-MM.");
    }

    @Test
    void severalReasonsForTheSameErrorBecomeAList() {
        // Testa: um erro com mais do que uma razão.
        // Como: o 403 de um POST de administrador, que falha pelo papel ou pelo cabeçalho CSRF.
        // Espera: as duas razões em lista.
        assertThat(reason("post", "/api/admin/hubs", "403")).isEqualTo("""
                - The account does not have the role admin.
                - The X-XSRF-TOKEN header is missing or wrong.""");
    }

    @Test
    void aPublicEndpointDoesNotAskForASession() {
        // Testa: que os pedidos públicos não mostram o erro de falta de sessão.
        // Como: lê a lista pública de clientes e o pedido da conta atual, que precisa de sessão.
        // Espera: nenhum erro no primeiro, 401 no segundo; o login só fala do cabeçalho e das credenciais.
        assertThat(errorsOf("get", "/api/clients")).isEmpty();
        assertThat(errorsOf("get", "/api/auth/me")).containsExactly("401");
        assertThat(errorsOf("post", "/api/auth/login")).containsExactly("400", "401");
        assertThat(reason("post", "/api/auth/login", "401")).isEqualTo("""
                - The X-XSRF-TOKEN header is missing or wrong.
                - The email or the password is wrong, or the account is not active.""");
    }

    @Test
    void everyEndpointSaysWhoMayCallIt() {
        // Testa: que cada pedido diz que papel é preciso, incluindo o logout, que não tem controller.
        // Como: percorre as operações e lê a descrição de algumas.
        // Espera: todas com descrição, e a do papel certo.
        for (var path : docs.path("paths").propertyNames()) {
            for (var method : docs.path("paths").path(path).propertyNames()) {
                assertThat(docs.path("paths").path(path).path(method).path("description").asString())
                        .as(method + " " + path).isNotBlank();
            }
        }
        assertThat(docs.path("paths").path("/api/client/kpis").path("get").path("description").asString())
                .isEqualTo("Only for the role **client manager**.");
        assertThat(docs.path("paths").has("/api/auth/logout")).isTrue();
    }

    @Test
    void everyDocumentedErrorIsOfAnEndpointThatExists() {
        // Testa: que api-errors.txt não fica com pedidos que mudaram de nome ou foram apagados.
        // Como: procura cada pedido do ficheiro na documentação gerada.
        // Espera: todos existem.
        assertThat(documented.endpoints()).isNotEmpty().allSatisfy(endpoint -> {
            var parts= endpoint.split(" ");
            assertThat(docs.path("paths").path(parts[1]).has(parts[0].toLowerCase(Locale.ROOT))).isTrue();
        });
    }
}
