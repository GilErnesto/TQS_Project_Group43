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
        mvc.perform(get("/api/user/notifications")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/user/notifications")).andExpect(status().isUnauthorized());
    }
}
