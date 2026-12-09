package pt.ua.tqs.penedomove.client;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@WebMvcTest(ClientRulesController.class)
@Import(SecurityConfig.class)
class ClientRulesControllerTest {

    private static final String MANAGER= "manager@example.com";
    private static final ClientRules RULES= new ClientRules(Instant.parse("2026-12-08T10:00:00Z"), 90,
            new BigDecimal("0.50"), new BigDecimal("3.00"),
            List.of(new ClientRules.Rate(VehicleType.E_BIKE, UserProfile.TOURIST, new BigDecimal("0.20"))));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientRulesService service;

    @Test
    void theManagerSeesTheRules() throws Exception {
        // Testa: GET /api/client/rules devolve as regras atuais.
        // Como: o service devolve 90 min, 0.50 €/min extra, 3.00 € de no-show e um preço.
        // Espera: 200 com todos os valores.
        given(service.rules(MANAGER)).willReturn(RULES);

        mvc.perform(get("/api/client/rules").with(user(MANAGER).roles("CLIENT_MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validFrom").value("2026-12-08T10:00:00Z"))
                .andExpect(jsonPath("$.maxDurationMinutes").value(90))
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.50))
                .andExpect(jsonPath("$.noShowFee").value(3.00))
                .andExpect(jsonPath("$.rates[0].vehicleType").value("E_BIKE"))
                .andExpect(jsonPath("$.rates[0].userProfile").value("TOURIST"))
                .andExpect(jsonPath("$.rates[0].pricePerMinute").value(0.20));
    }

    @Test
    void theManagerReplacesTheRules() throws Exception {
        // Testa: PUT /api/client/rules envia as novas regras ao service.
        // Como: um pedido com os valores de RULES.
        // Espera: 200 com as regras guardadas.
        var request= new ClientRulesRequest(90, new BigDecimal("0.50"), new BigDecimal("3.00"), RULES.rates());
        given(service.replace(MANAGER, request)).willReturn(RULES);

        mvc.perform(put("/api/client/rules").with(csrf()).with(user(MANAGER).roles("CLIENT_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maxDurationMinutes":90,"overtimeRatePerMinute":0.50,"noShowFee":3.00,
                                 "rates":[{"vehicleType":"E_BIKE","userProfile":"TOURIST","pricePerMinute":0.20}]}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxDurationMinutes").value(90));
    }

    @Test
    void invalidRulesAnswer400WithTheMessage() throws Exception {
        // Testa: uma regra inválida chega ao cliente como 400 com a mensagem.
        // Como: o service recusa a duração máxima.
        // Espera: 400 {"message": ...}.
        given(service.replace(eq(MANAGER), any()))
                .willThrow(new InvalidRulesException("The maximum duration must be between 1 and 1440 minutes."));

        mvc.perform(put("/api/client/rules").with(csrf()).with(user(MANAGER).roles("CLIENT_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"maxDurationMinutes\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The maximum duration must be between 1 and 1440 minutes."));
    }

    @Test
    void onlyClientManagersSeeTheRules() throws Exception {
        // Testa: as regras são só para gestores de cliente.
        // Como: um utilizador comum e um pedido sem sessão.
        // Espera: 403 e 401.
        mvc.perform(get("/api/client/rules").with(user("u@example.com").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/client/rules")).andExpect(status().isUnauthorized());
    }
}
