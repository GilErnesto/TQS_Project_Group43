package pt.ua.tqs.penedomove.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(RoleChangeController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "boss@example.com", roles= "ADMIN")
class RoleChangeControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RoleChangeService service;

    @Test
    void changeUsesTheLoggedInAdminAsAuthor() throws Exception {
        given(service.changeRole("a1", Role.TECHNICIAN, "boss@example.com"))
                .willReturn(new Account("a1", "Rui", "rui@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.ACTIVE));

        mvc.perform(put("/api/admin/accounts/a1/role").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"TECHNICIAN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("a1"))
                .andExpect(jsonPath("$.role").value("TECHNICIAN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void unknownRoleValueIsRefused() throws Exception {
        mvc.perform(put("/api/admin/accounts/a1/role").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"BOSS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void missingRoleIsRefused() throws Exception {
        mvc.perform(put("/api/admin/accounts/a1/role").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void unknownAccountIsNotFound() throws Exception {
        given(service.changeRole(any(), any(), any())).willThrow(new AccountNotFoundException("zzz"));

        mvc.perform(put("/api/admin/accounts/zzz/role").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void recordedChangesAreListedWithAuthorAndTime() throws Exception {
        given(service.changes()).willReturn(List.of(
                new RoleChange("a1", Role.USER, Role.TECHNICIAN, "boss@example.com", Instant.parse("2026-11-28T12:00:00Z"))));

        mvc.perform(get("/api/admin/role-changes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].accountId").value("a1"))
                .andExpect(jsonPath("$[0].from").value("USER"))
                .andExpect(jsonPath("$[0].to").value("TECHNICIAN"))
                .andExpect(jsonPath("$[0].author").value("boss@example.com"))
                .andExpect(jsonPath("$[0].at").value("2026-11-28T12:00:00Z"));
    }
}
