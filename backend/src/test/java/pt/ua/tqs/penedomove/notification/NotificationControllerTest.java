package pt.ua.tqs.penedomove.notification;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "emma@a.com", roles= "USER")
class NotificationControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private NotificationRepository notifications;

    @Test
    void userSeesTheirOwnNotifications() throws Exception {
        // Testa: que GET /api/user/notifications devolve só as notificações do utilizador autenticado.
        // Como: mock de forUser("emma@a.com") com uma notificação ZONE_EXIT por ler; pedido GET como USER.
        // Espera: 200 e JSON com id, type, message e createdAt da notificação.
        given(notifications.forUser("emma@a.com")).willReturn(List.of(new Notification(
                "n1", "ZONE_EXIT", "O veículo EB-001 saiu da zona permitida. Volte à zona.",
                Instant.parse("2026-12-01T10:00:00Z"), null)));

        mvc.perform(get("/api/user/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("n1"))
                .andExpect(jsonPath("$[0].type").value("ZONE_EXIT"))
                .andExpect(jsonPath("$[0].message").value("O veículo EB-001 saiu da zona permitida. Volte à zona."))
                .andExpect(jsonPath("$[0].createdAt").value("2026-12-01T10:00:00Z"));
    }

    @Test
    @WithMockUser(roles= "ADMIN")
    void onlyUsersHaveNotifications() throws Exception {
        // Testa: que um administrador não acede às notificações de utilizador.
        // Como: pedido GET /api/user/notifications com a role ADMIN.
        // Espera: 403 Forbidden.
        mvc.perform(get("/api/user/notifications")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um visitante sem sessão não acede às notificações.
        // Como: pedido GET /api/user/notifications com utilizador anónimo (@WithAnonymousUser).
        // Espera: 401 Unauthorized.
        mvc.perform(get("/api/user/notifications")).andExpect(status().isUnauthorized());
    }
}
