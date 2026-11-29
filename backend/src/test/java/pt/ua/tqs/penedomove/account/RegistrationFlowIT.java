package pt.ua.tqs.penedomove.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.resident.ResidentStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RegistrationFlowIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository repository;

    @Autowired
    private ClientRepository clients;

    @Autowired
    private ResidentService residents;

    @Test
    void registrationCreatesAUserAccountAndTheSameEmailIsThenRefused() throws Exception {
        mvc.perform(register("flow1@example.com", "correct-horse", true))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));
        assertThat(repository.findByEmail("flow1@example.com")).isPresent();

        mvc.perform(register("FLOW1@example.com", "other-password", true))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The email flow1@example.com is already registered"));
    }

    @Test
    void refusedTermsCreateNoAccountAndALaterRegistrationWorks() throws Exception {
        mvc.perform(register("flow2@example.com", "correct-horse", false)).andExpect(status().isBadRequest());
        assertThat(repository.findByEmail("flow2@example.com")).isEmpty();

        mvc.perform(register("flow2@example.com", "correct-horse", true)).andExpect(status().isCreated());
    }

    @Test
    void roleAndOrganisationInTheRequestAreIgnored() throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Eve\",\"email\":\"flow5@example.com\",\"password\":\"correct-horse\","
                                + "\"acceptedTerms\":true,\"role\":\"CLIENT_MANAGER\",\"clientId\":\"A\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));

        var stored= repository.findByEmail("flow5@example.com").orElseThrow();
        assertThat(stored.role()).isEqualTo(Role.USER);
        assertThat(stored.clientId()).isNull();
    }

    @Test
    void registeringAsResidentOfAKnownClientCreatesAPendingRequest() throws Exception {
        var regClient= java.util.UUID.randomUUID().toString();
        clients.save(new Client(regClient, "Registration Client", ClientType.MUNICIPALITY));

        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Marta\",\"email\":\"flow6@example.com\",\"password\":\"correct-horse\","
                                + "\"acceptedTerms\":true,\"residentOfClientId\":\"" + regClient + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));

        var id= repository.findByEmail("flow6@example.com").orElseThrow().id();
        assertThat(residents.requestsOf(id)).singleElement().satisfies(request -> {
            assertThat(request.clientId()).isEqualTo(regClient);
            assertThat(request.status()).isEqualTo(ResidentStatus.PENDING);
        });
        assertThat(residents.isApprovedResident(id, regClient)).isFalse();
    }

    @Test
    void registeringAsResidentOfAnUnknownClientIsRefusedAndCreatesNoAccount() throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Marta\",\"email\":\"flow7@example.com\",\"password\":\"correct-horse\","
                                + "\"acceptedTerms\":true,\"residentOfClientId\":\"no-such-client\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client: no-such-client"));

        assertThat(repository.findByEmail("flow7@example.com")).isEmpty();
    }

    @Test
    void shortPasswordIsRefusedWithTheConfiguredMinimum() throws Exception {
        mvc.perform(register("flow3@example.com", "1234567", true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The password must have at least 8 characters"));
        assertThat(repository.findByEmail("flow3@example.com")).isEmpty();
    }

    @Test
    void storedPasswordIsHashed() throws Exception {
        mvc.perform(register("flow4@example.com", "correct-horse", true)).andExpect(status().isCreated());

        assertThat(repository.findByEmail("flow4@example.com").orElseThrow().passwordHash())
                .startsWith("$2")
                .doesNotContain("correct-horse");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder register(
            String email, String password, boolean acceptedTerms) {
        return post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                "{\"name\":\"Emma\",\"email\":\"%s\",\"password\":\"%s\",\"acceptedTerms\":%s}"
                        .formatted(email, password, acceptedTerms));
    }
}
