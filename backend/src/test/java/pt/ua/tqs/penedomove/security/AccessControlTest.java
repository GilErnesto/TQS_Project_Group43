package pt.ua.tqs.penedomove.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AccessControlTest {

    private static final Map<String, String> AREA_OF_ROLE= Map.of(
            "USER", "/api/user/area",
            "CLIENT_MANAGER", "/api/client/area",
            "TECHNICIAN", "/api/technician/area",
            "ADMIN", "/api/admin/area");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ServerProperties serverProperties;

    @Test
    void requestWithoutSessionIsUnauthorizedAndReturnsNoData() throws Exception {
        for (var area : AREA_OF_ROLE.values()) {
            mvc.perform(get(area)).andExpect(status().isUnauthorized()).andExpect(content().string(""));
        }
        mvc.perform(get("/api/technician/alerts")).andExpect(status().isUnauthorized()).andExpect(content().string(""));
    }

    @Test
    void everyRoleReachesItsOwnAreaAndIsForbiddenFromTheOthers() throws Exception {
        for (var role : AREA_OF_ROLE.keySet()) {
            for (var entry : AREA_OF_ROLE.entrySet()) {
                var request= get(entry.getValue()).with(user("someone").roles(role));
                if (entry.getKey().equals(role)) {
                    mvc.perform(request).andExpect(status().isNotFound());
                } else {
                    mvc.perform(request).andExpect(status().isForbidden()).andExpect(content().string(""));
                }
            }
        }
    }

    @Test
    void technicianReachesTheAlertsAndOtherRolesDoNot() throws Exception {
        mvc.perform(get("/api/technician/alerts").with(user("t").roles("TECHNICIAN"))).andExpect(status().isOk());
        for (var role : new String[] {"USER", "CLIENT_MANAGER", "ADMIN"}) {
            mvc.perform(get("/api/technician/alerts").with(user("x").roles(role)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(""));
        }
    }

    @Test
    void registrationAndLoginAreOpenToAnonymousRequests() throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void clientListIsPublicSoVisitorsCanPickAClient() throws Exception {
        mvc.perform(get("/api/clients")).andExpect(status().isOk());
    }

    @Test
    void passwordSetupIsOpenToAnonymousVisitors() throws Exception {
        mvc.perform(get("/api/auth/password-setup/unknown-token")).andExpect(status().isNotFound());
        mvc.perform(post("/api/auth/password-setup").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void healthEndpointStaysPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void stateChangingRequestWithoutCsrfTokenIsForbidden() throws Exception {
        mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void sessionsExpireAfterThirtyDaysOfInactivity() {
        assertThat(serverProperties.getServlet().getSession().getTimeout()).isEqualTo(Duration.ofDays(30));
    }
}
