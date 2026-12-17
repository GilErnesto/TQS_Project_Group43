package pt.ua.tqs.penedomove.payment;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(AdminChargeController.class)
@Import(SecurityConfig.class)
class AdminChargeControllerTest {

    private static final String URL= "/api/admin/charges/c1/refund";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChargeRefundService service;

    @MockitoBean
    private AdminChargeRepository charges;

    @Test
    void anAdminRefundsACharge() throws Exception {
        // Testa: POST /api/admin/charges/{id}/refund.
        // Como: o service devolve a cobrança reembolsada.
        // Espera: 200 com a cobrança REFUNDED.
        given(service.refund("c1")).willReturn(new RefundedCharge("c1", ChargeKind.TRIP, new BigDecimal("4.50"),
                ChargeStatus.REFUNDED, Instant.parse("2026-12-11T10:00:00Z")));

        mvc.perform(post(URL).with(csrf()).with(user("admin@a.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("c1"))
                .andExpect(jsonPath("$.amount").value(4.50))
                .andExpect(jsonPath("$.status").value("REFUNDED"))
                .andExpect(jsonPath("$.refundedAt").value("2026-12-11T10:00:00Z"));
    }

    @Test
    void aRefusedRefundAnswersWithTheMessage() throws Exception {
        // Testa: a recusa do service chega ao administrador.
        // Como: o service recusa com 409.
        // Espera: 409 e a mensagem.
        given(service.refund("c1")).willThrow(ChargeException.conflict("The charge was already refunded."));

        mvc.perform(post(URL).with(csrf()).with(user("admin@a.com").roles("ADMIN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The charge was already refunded."));
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "TECHNICIAN"})
    void otherRolesAreForbidden(String role) throws Exception {
        // Testa: só o administrador devolve dinheiro.
        // Como: pedido com outros papéis.
        // Espera: 403.
        mvc.perform(post(URL).with(csrf()).with(user("x@a.com").roles(role))).andExpect(status().isForbidden());
    }

    @Test
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: sem sessão não há devoluções.
        // Como: pedido anónimo.
        // Espera: 401.
        mvc.perform(post(URL).with(csrf())).andExpect(status().isUnauthorized());
    }
}
