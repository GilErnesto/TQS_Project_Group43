package pt.ua.tqs.penedomove.client;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.payment.ChargeKind;
import pt.ua.tqs.penedomove.payment.ChargeStatus;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ClientRevenueController.class)
@Import(SecurityConfig.class)
class ClientRevenueControllerTest {

    private static final String MANAGER= "manager@example.com";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientRevenueService service;

    @Test
    void theManagerSeesTheRevenueOfAMonth() throws Exception {
        // Testa: GET /api/client/revenue devolve o total, a comissão, o líquido e o que falta pagar.
        // Como: o service devolve 30 € cobrados, 3 € de comissão e uma viagem por pagar.
        // Espera: 200 com todos os valores.
        given(service.monthOf(MANAGER, "2026-12")).willReturn(new ClientRevenue("2026-12", new BigDecimal("10.00"), 3,
                new BigDecimal("30.00"), new BigDecimal("3.00"), new BigDecimal("27.00"), new BigDecimal("4.50"),
                List.of(new ClientRevenue.UnpaidCharge("x1", ChargeKind.TRIP, "EB-001",
                        Instant.parse("2026-12-03T10:00:00Z"), new BigDecimal("4.50"), ChargeStatus.UNPAID))));

        mvc.perform(get("/api/client/revenue").param("month", "2026-12").with(user(MANAGER).roles("CLIENT_MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-12"))
                .andExpect(jsonPath("$.commissionPct").value(10.00))
                .andExpect(jsonPath("$.paidCharges").value(3))
                .andExpect(jsonPath("$.totalCharged").value(30.00))
                .andExpect(jsonPath("$.commission").value(3.00))
                .andExpect(jsonPath("$.net").value(27.00))
                .andExpect(jsonPath("$.unpaidTotal").value(4.50))
                .andExpect(jsonPath("$.unpaid[0].kind").value("TRIP"))
                .andExpect(jsonPath("$.unpaid[0].vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$.unpaid[0].chargedAt").value("2026-12-03T10:00:00Z"))
                .andExpect(jsonPath("$.unpaid[0].status").value("UNPAID"));
    }

    @Test
    void anInvalidMonthAnswers400WithTheMessage() throws Exception {
        // Testa: um mês inválido chega ao gestor como 400 com a mensagem.
        // Como: o service recusa o mês.
        // Espera: 400 e a mensagem.
        given(service.monthOf(MANAGER, "nope")).willThrow(new InvalidMonthException());

        mvc.perform(get("/api/client/revenue").param("month", "nope").with(user(MANAGER).roles("CLIENT_MANAGER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The month must be written as YYYY-MM."));
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "TECHNICIAN", "ADMIN"})
    void otherRolesAreForbidden(String role) throws Exception {
        // Testa: só o gestor de cliente vê as receitas.
        // Como: pedido com outros papéis.
        // Espera: 403.
        mvc.perform(get("/api/client/revenue").with(user("x@example.com").roles(role))).andExpect(status().isForbidden());
    }

    @Test
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: sem sessão não há receitas.
        // Como: pedido anónimo.
        // Espera: 401.
        mvc.perform(get("/api/client/revenue")).andExpect(status().isUnauthorized());
    }
}
