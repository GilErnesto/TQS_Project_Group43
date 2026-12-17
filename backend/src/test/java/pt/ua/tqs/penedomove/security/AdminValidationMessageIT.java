package pt.ua.tqs.penedomove.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AdminValidationMessageIT {

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @CsvSource(delimiter= '|', value= {
        "/api/admin/hubs|{\"code\":\"HUB-X\",\"clientId\":\"c\",\"name\":\"\",\"location\":{\"lat\":41.5,\"lon\":-7.6},\"capacity\":5}|The name is required",
        "/api/admin/clients|{}|",
        "/api/admin/vehicles|{}|",
        "/api/admin/zones|{}|"
    })
    void invalidAdminBodyAnswers400WithAMessage(String path, String body, String expected) throws Exception {
        // Testa: um corpo inválido num endpoint admin responde 400 com a chave "message".
        // Como: POST como admin com um corpo vazio ou com campo em falta, em hubs, clientes, veículos e zonas.
        // Espera: estado 400 e um "message" não vazio (no caso dos hubs, o texto da validação).
        var result= mvc.perform(post(path).with(csrf()).with(user("admin@penedomove.test").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        if (expected != null && !expected.isBlank()) {
            result.andExpect(jsonPath("$.message").value(expected));
        }
    }

    @Test
    void messagesOfSeveralFieldsAreSortedAndJoined() throws Exception {
        // Testa: vários erros de validação juntam-se numa só mensagem ordenada.
        // Como: POST de um hub sem nome e com capacidade 0.
        // Espera: a mensagem contém os dois textos separados por "; " e por ordem alfabética.
        mvc.perform(post("/api/admin/hubs").with(csrf()).with(user("admin@penedomove.test").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"HUB-X\",\"clientId\":\"c\",\"name\":\"\",\"location\":{\"lat\":41.5,\"lon\":-7.6},\"capacity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The capacity is at least 1; The name is required"));
    }
}
