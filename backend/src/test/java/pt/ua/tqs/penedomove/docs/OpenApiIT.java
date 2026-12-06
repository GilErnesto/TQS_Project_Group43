package pt.ua.tqs.penedomove.docs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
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
}
