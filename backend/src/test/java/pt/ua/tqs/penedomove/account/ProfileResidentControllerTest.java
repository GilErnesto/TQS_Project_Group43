package pt.ua.tqs.penedomove.account;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.resident.ResidentRequest;
import pt.ua.tqs.penedomove.resident.ResidentRequestExistsException;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.resident.ResidentStatus;
import pt.ua.tqs.penedomove.resident.UnknownClientException;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(ProfileResidentController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "marta@example.com", roles= "USER")
class ProfileResidentControllerTest {

    private static final ResidentRequest PENDING= new ResidentRequest(
            "r1", "u1", "penedo", ResidentStatus.PENDING, Instant.parse("2026-11-29T10:00:00Z"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ResidentService residents;

    @MockitoBean
    private AccountRepository accounts;

    @BeforeEach
    void setUp() {
        given(accounts.findByEmail("marta@example.com"))
                .willReturn(Optional.of(new Account("u1", "Marta", "marta@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE)));
    }

    @Test
    void requestingResidentStatusCreatesAPendingRequest() throws Exception {
        given(residents.request("u1", "penedo")).willReturn(PENDING);

        mvc.perform(post("/api/user/resident-requests").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clientId\":\"penedo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("r1"))
                .andExpect(jsonPath("$.clientId").value("penedo"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void blankClientIdIsABadRequest() throws Exception {
        mvc.perform(post("/api/user/resident-requests").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clientId\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void unknownClientIsABadRequestWithAClearMessage() throws Exception {
        given(residents.request("u1", "zzz")).willThrow(new UnknownClientException("zzz"));

        mvc.perform(post("/api/user/resident-requests").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clientId\":\"zzz\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client: zzz"));
    }

    @Test
    void repeatedRequestIsAConflictWithAClearMessage() throws Exception {
        given(residents.request("u1", "penedo")).willThrow(new ResidentRequestExistsException("penedo"));

        mvc.perform(post("/api/user/resident-requests").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"clientId\":\"penedo\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "A resident request for client penedo is already pending or approved"));
    }

    @Test
    void profileListsTheUsersOwnRequestsWithTheirStatus() throws Exception {
        given(residents.requestsOf("u1")).willReturn(List.of(PENDING));

        mvc.perform(get("/api/user/resident-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clientId").value("penedo"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }
}
