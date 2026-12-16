package pt.ua.tqs.penedomove.account;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.resident.UnknownClientException;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(AccountAdminController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "boss@example.com", roles= "ADMIN")
class AccountAdminControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AccountAdministrationService service;

    @Test
    void creatingAClientManagerReturnsThePendingAccountWithoutAnyTokenOrPassword() throws Exception {
        // Testa: que criar um gestor de cliente devolve a conta pendente sem token nem palavra-passe.
        // Como: o serviço mockado devolve a conta a1 em PENDING_PASSWORD para Carlos da org-a; faz POST com csrf.
        // Espera: HTTP 201 com status PENDING_PASSWORD, role e clientId certos, sem passwordHash nem token no corpo.
        given(service.createStaffAccount("Carlos", "carlos@org.test", Role.CLIENT_MANAGER, "org-a")).willReturn(
                new Account("a1", "Carlos", "carlos@org.test", null, Role.CLIENT_MANAGER, "org-a",
                        AccountStatus.PENDING_PASSWORD));

        mvc.perform(post("/api/admin/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"Carlos\",\"email\":\"carlos@org.test\",\"role\":\"CLIENT_MANAGER\",\"clientId\":\"org-a\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("a1"))
                .andExpect(jsonPath("$.email").value("carlos@org.test"))
                .andExpect(jsonPath("$.role").value("CLIENT_MANAGER"))
                .andExpect(jsonPath("$.clientId").value("org-a"))
                .andExpect(jsonPath("$.status").value("PENDING_PASSWORD"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(content().string(not(containsString("token"))));
    }

    @Test
    void invalidRequestsAreRefusedBeforeReachingTheService() throws Exception {
        // Testa: que pedidos com nome vazio, email inválido, papel em falta ou papel inexistente são recusados.
        // Como: repete um POST com csrf para cada um dos quatro JSON inválidos; no fim confirma zero chamadas ao serviço.
        // Espera: HTTP 400 com campo message em cada caso e createStaffAccount nunca chamado.
        for (var json : new String[] {
            "{\"name\":\"\",\"email\":\"a@b.test\",\"role\":\"TECHNICIAN\"}",
            "{\"name\":\"A\",\"email\":\"not-an-email\",\"role\":\"TECHNICIAN\"}",
            "{\"name\":\"A\",\"email\":\"a@b.test\"}",
            "{\"name\":\"A\",\"email\":\"a@b.test\",\"role\":\"BOSS\"}"}) {
            mvc.perform(post("/api/admin/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        verify(service, never()).createStaffAccount(any(), any(), any(), any());
    }

    @Test
    void serviceErrorsBecomeClearMessages() throws Exception {
        // Testa: que as exceções do serviço chegam ao cliente como erros HTTP com mensagens claras.
        // Como: o serviço mockado lança três exceções distintas; faz três POST, um por cada uma.
        // Espera: 400 com a mensagem de técnico com cliente, 400 com "Unknown client: zzz" e 409 de email repetido.
        given(service.createStaffAccount("A", "a@b.test", Role.TECHNICIAN, "org-a"))
                .willThrow(new InvalidStaffAccountException("A technician cannot belong to a client"));
        given(service.createStaffAccount("B", "b@b.test", Role.CLIENT_MANAGER, "zzz"))
                .willThrow(new UnknownClientException("zzz"));
        given(service.createStaffAccount("C", "c@b.test", Role.TECHNICIAN, null))
                .willThrow(new EmailAlreadyRegisteredException("c@b.test"));

        mvc.perform(post("/api/admin/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"A\",\"email\":\"a@b.test\",\"role\":\"TECHNICIAN\",\"clientId\":\"org-a\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A technician cannot belong to a client"));
        mvc.perform(post("/api/admin/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"B\",\"email\":\"b@b.test\",\"role\":\"CLIENT_MANAGER\",\"clientId\":\"zzz\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client: zzz"));
        mvc.perform(post("/api/admin/accounts").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
                        "{\"name\":\"C\",\"email\":\"c@b.test\",\"role\":\"TECHNICIAN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The email c@b.test is already registered"));
    }

    @Test
    void deactivateUsesTheLoggedInAdminAsAuthorAndReturnsTheAccount() throws Exception {
        // Testa: que desativar uma conta usa o admin autenticado como autor e devolve a conta desativada.
        // Como: o serviço mockado devolve a conta t1 em DEACTIVATED para o autor boss@example.com; faz POST com csrf.
        // Espera: HTTP 200 com status DEACTIVATED.
        given(service.deactivate("t1", "boss@example.com")).willReturn(
                new Account("t1", "Sofia", "sofia@example.com", "hash", Role.TECHNICIAN, null, AccountStatus.DEACTIVATED));

        mvc.perform(post("/api/admin/accounts/t1/deactivate").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEACTIVATED"));
    }

    @Test
    void deactivateErrorsAreNotFoundAndConflict() throws Exception {
        // Testa: que desativar uma conta inexistente dá 404 e desativar a própria conta dá 409.
        // Como: o serviço lança AccountNotFoundException para "nope" e SelfDeactivationException para "me"; faz dois POST.
        // Espera: HTTP 404 no primeiro caso e HTTP 409 com a mensagem "An admin cannot deactivate their own account".
        given(service.deactivate("nope", "boss@example.com")).willThrow(new AccountNotFoundException("nope"));
        given(service.deactivate("me", "boss@example.com")).willThrow(new SelfDeactivationException());

        mvc.perform(post("/api/admin/accounts/nope/deactivate").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/api/admin/accounts/me/deactivate").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An admin cannot deactivate their own account"));
    }

    @Test
    void accountsAreListedWithoutPasswordHashes() throws Exception {
        // Testa: que o admin recebe a lista de contas sem hashes de palavra-passe.
        // Como: o serviço mockado devolve duas contas para o pedido sem papel; faz GET /api/admin/accounts.
        // Espera: HTTP 200 com as duas contas, os seus papéis, cliente e estado, e sem passwordHash.
        given(service.accounts(null)).willReturn(List.of(
                new Account("a1", "Ana", "ana@org.test", "secret-hash", Role.CLIENT_MANAGER, "org-a", AccountStatus.ACTIVE),
                new Account("a2", "Rui", "rui@org.test", "secret-hash", Role.TECHNICIAN, null, AccountStatus.DEACTIVATED)));

        mvc.perform(get("/api/admin/accounts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("a1"))
                .andExpect(jsonPath("$[0].role").value("CLIENT_MANAGER"))
                .andExpect(jsonPath("$[0].clientId").value("org-a"))
                .andExpect(jsonPath("$[1].status").value("DEACTIVATED"))
                .andExpect(content().string(not(containsString("secret-hash"))));
    }

    @Test
    void accountsCanBeFilteredByRole() throws Exception {
        // Testa: que o parâmetro role chega ao serviço como filtro.
        // Como: o serviço mockado devolve uma conta para TECHNICIAN; faz GET com role=TECHNICIAN e depois com role=BOSS.
        // Espera: 200 com a conta do técnico no primeiro, 400 no papel inexistente.
        given(service.accounts(Role.TECHNICIAN)).willReturn(List.of(
                new Account("a2", "Rui", "rui@org.test", null, Role.TECHNICIAN, null, AccountStatus.ACTIVE)));

        mvc.perform(get("/api/admin/accounts").param("role", "TECHNICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("rui@org.test"));
        mvc.perform(get("/api/admin/accounts").param("role", "BOSS"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles= "TECHNICIAN")
    void onlyAdminsCanListAccounts() throws Exception {
        // Testa: que só o admin pode ver a lista de contas.
        // Como: faz GET /api/admin/accounts com um utilizador de papel TECHNICIAN.
        // Espera: HTTP 403 e o serviço nunca é chamado.
        mvc.perform(get("/api/admin/accounts")).andExpect(status().isForbidden());
        verify(service, never()).accounts(any());
    }
}
