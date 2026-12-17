package pt.ua.tqs.penedomove.payment;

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
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(AdminChargeController.class)
@Import(SecurityConfig.class)
class AdminChargeListControllerTest {

    private static final String URL= "/api/admin/charges";

    private static final AdminCharge PAID= new AdminCharge("c1", ChargeKind.TRIP, new BigDecimal("4.50"),
            ChargeStatus.PAID, Instant.parse("2026-12-10T09:00:00Z"), Instant.parse("2026-12-10T09:01:00Z"), "Ana",
            "ana@example.com", "EB-001", "Demo Municipality");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChargeRefundService refunds;

    @MockitoBean
    private AdminChargeRepository charges;

    @Test
    void anAdminListsTheChargesWithWhoPaidAndForWhich() throws Exception {
        // Testa: GET /api/admin/charges.
        // Como: o repositório devolve uma cobrança paga.
        // Espera: 200 com os campos da cobrança, do utilizador, do veículo e do cliente.
        given(charges.list(null)).willReturn(List.of(PAID));

        mvc.perform(get(URL).with(user("admin@a.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("c1"))
                .andExpect(jsonPath("$[0].kind").value("TRIP"))
                .andExpect(jsonPath("$[0].amount").value(4.50))
                .andExpect(jsonPath("$[0].status").value("PAID"))
                .andExpect(jsonPath("$[0].paidAt").value("2026-12-10T09:01:00Z"))
                .andExpect(jsonPath("$[0].userName").value("Ana"))
                .andExpect(jsonPath("$[0].userEmail").value("ana@example.com"))
                .andExpect(jsonPath("$[0].vehicleCode").value("EB-001"))
                .andExpect(jsonPath("$[0].clientName").value("Demo Municipality"));
    }

    @Test
    void theStatusFilterReachesTheRepository() throws Exception {
        // Testa: GET /api/admin/charges?status=PAID.
        // Como: o repositório só responde ao filtro PAID.
        // Espera: 200 com a cobrança paga.
        given(charges.list(ChargeStatus.PAID)).willReturn(List.of(PAID));

        mvc.perform(get(URL).param("status", "PAID").with(user("admin@a.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("c1"));
    }

    @Test
    void anUnknownStatusIsABadRequest() throws Exception {
        // Testa: um estado que não existe.
        // Como: pedido com status=NOPE.
        // Espera: 400.
        mvc.perform(get(URL).param("status", "NOPE").with(user("admin@a.com").roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings= {"USER", "CLIENT_MANAGER", "TECHNICIAN"})
    void otherRolesAreForbidden(String role) throws Exception {
        // Testa: só o administrador vê as cobranças de todos.
        // Como: pedido com outros papéis.
        // Espera: 403.
        mvc.perform(get(URL).with(user("x@a.com").roles(role))).andExpect(status().isForbidden());
    }

    @Test
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: sem sessão não há listagem.
        // Como: pedido anónimo.
        // Espera: 401.
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }
}
