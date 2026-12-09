package pt.ua.tqs.penedomove.payment;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ChargeController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "emma@a.com", roles= "USER")
class ChargeControllerTest {

    private static final OpenCharge TRIP_CHARGE= new OpenCharge("c1", ChargeKind.TRIP, "t1", null, new BigDecimal("4.50"),
            ChargeStatus.PENDING, Instant.parse("2026-12-09T09:40:00Z"), Instant.parse("2026-12-09T10:10:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ChargeService service;

    @Test
    void listsWhatTheUserStillOwes() throws Exception {
        // Testa: GET /api/user/charges.
        // Como: o serviço devolve uma cobrança de viagem em aberto.
        // Espera: 200 com id, tipo, viagem, valor, estado e prazo, e sem dados de conta ou de método.
        given(service.open("emma@a.com")).willReturn(List.of(TRIP_CHARGE));

        mvc.perform(get("/api/user/charges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("c1"))
                .andExpect(jsonPath("$[0].kind").value("TRIP"))
                .andExpect(jsonPath("$[0].tripId").value("t1"))
                .andExpect(jsonPath("$[0].amount").value(4.50))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].dueAt").value("2026-12-09T10:10:00Z"))
                .andExpect(jsonPath("$[0].accountId").doesNotExist());
    }

    @Test
    void payingAnswersWithTheSettledCharge() throws Exception {
        // Testa: POST /api/user/charges/{id}/pay.
        // Como: o serviço devolve a cobrança já paga.
        // Espera: 200 com estado PAID.
        given(service.pay("emma@a.com", "c1")).willReturn(TRIP_CHARGE.paid());

        mvc.perform(post("/api/user/charges/c1/pay").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("c1"))
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    @Test
    void serviceErrorsKeepTheirStatusAndMessage() throws Exception {
        // Testa: erros ao pagar.
        // Como: o serviço recusa com 409 (sem método) e depois com 404 (cobrança desconhecida).
        // Espera: o mesmo estado e {"message"} tal como vêm do serviço.
        given(service.pay("emma@a.com", "c1"))
                .willThrow(ChargeException.conflict("Add a payment method before paying."));
        given(service.pay("emma@a.com", "c9"))
                .willThrow(ChargeException.notFound("There is no charge to pay with this id."));

        mvc.perform(post("/api/user/charges/c1/pay").with(csrf()))
                .andExpect(status().is(HttpStatus.CONFLICT.value()))
                .andExpect(jsonPath("$.message").value("Add a payment method before paying."));
        mvc.perform(post("/api/user/charges/c9/pay").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("There is no charge to pay with this id."));
    }

    @Test
    @WithAnonymousUser
    void withoutASessionTheAnswerIs401() throws Exception {
        // Testa: acesso sem sessão.
        // Como: GET e POST sem utilizador.
        // Espera: 401 sem corpo.
        mvc.perform(get("/api/user/charges")).andExpect(status().isUnauthorized()).andExpect(content().string(""));
        mvc.perform(post("/api/user/charges/c1/pay").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username= "carlos@a.com", roles= "CLIENT_MANAGER")
    void otherRolesAreForbidden() throws Exception {
        // Testa: só o papel USER paga cobranças.
        // Como: um gestor de cliente tenta listar e pagar.
        // Espera: 403.
        mvc.perform(get("/api/user/charges")).andExpect(status().isForbidden());
        mvc.perform(post("/api/user/charges/c1/pay").with(csrf())).andExpect(status().isForbidden());
    }
}
