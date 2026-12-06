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
        // Testa: que o registo HTTP cria uma conta USER e que o mesmo email em maiúsculas é depois recusado.
        // Como: faz POST /api/accounts com flow1@example.com e depois com FLOW1@example.com, e confirma a conta gravada.
        // Espera: 201 com papel USER na primeira vez e 409 com a mensagem de email já registado na segunda.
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
        // Testa: que recusar os termos não cria conta e que um registo posterior com termos aceites funciona.
        // Como: faz POST com acceptedTerms falso e confirma que não há conta; depois repete com termos aceites.
        // Espera: 400 e sem conta na primeira tentativa, e 201 na segunda.
        mvc.perform(register("flow2@example.com", "correct-horse", false)).andExpect(status().isBadRequest());
        assertThat(repository.findByEmail("flow2@example.com")).isEmpty();

        mvc.perform(register("flow2@example.com", "correct-horse", true)).andExpect(status().isCreated());
    }

    @Test
    void roleAndOrganisationInTheRequestAreIgnored() throws Exception {
        // Testa: que os campos role e clientId enviados no pedido são ignorados no registo.
        // Como: faz POST com role CLIENT_MANAGER e clientId "A" e lê a conta gravada pelo email.
        // Espera: 201 com papel USER na resposta, e a conta gravada com papel USER e clientId nulo.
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
        // Testa: que registar-se como residente de um cliente existente cria um pedido pendente.
        // Como: cria um cliente com UUID aleatório, faz POST com esse residentOfClientId e consulta os pedidos.
        // Espera: 201 com papel USER, um pedido PENDING para esse cliente e a conta ainda não é residente aprovada.
        var regClient= java.util.UUID.randomUUID().toString();
        clients.add(new Client(regClient, "Registration Client", ClientType.MUNICIPALITY));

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
        // Testa: que um residentOfClientId desconhecido é recusado e não cria conta.
        // Como: faz POST com residentOfClientId "no-such-client" e confirma que o email não ficou registado.
        // Espera: 400 com a mensagem "Unknown client: no-such-client" e sem conta gravada.
        mvc.perform(post("/api/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Marta\",\"email\":\"flow7@example.com\",\"password\":\"correct-horse\","
                                + "\"acceptedTerms\":true,\"residentOfClientId\":\"no-such-client\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client: no-such-client"));

        assertThat(repository.findByEmail("flow7@example.com")).isEmpty();
    }

    @Test
    void shortPasswordIsRefusedWithTheConfiguredMinimum() throws Exception {
        // Testa: que uma password abaixo do mínimo configurado é recusada com mensagem clara.
        // Como: faz POST com a password "1234567" e confirma que o email não ficou registado.
        // Espera: 400 com a mensagem "The password must have at least 8 characters" e sem conta.
        mvc.perform(register("flow3@example.com", "1234567", true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The password must have at least 8 characters"));
        assertThat(repository.findByEmail("flow3@example.com")).isEmpty();
    }

    @Test
    void storedPasswordIsHashed() throws Exception {
        // Testa: que a password guardada pelo registo HTTP está em hash BCrypt e não em claro.
        // Como: faz POST com a password "correct-horse" e lê o hash da conta gravada pelo email.
        // Espera: o hash começa por "$2" e não contém "correct-horse".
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
