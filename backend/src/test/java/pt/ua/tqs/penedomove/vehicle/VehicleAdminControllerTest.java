package pt.ua.tqs.penedomove.vehicle;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;

@WebMvcTest(VehicleAdminController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles= "ADMIN")
class VehicleAdminControllerTest {

    private static final String BODY= """
            {"code":"es-051","type":"E_SCOOTER","model":"Xiaomi 4 Pro","clientId":"c1","hubCode":"HUB-01"}""";
    private static final NewVehicle NEW= new NewVehicle("es-051", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "c1", "HUB-01");
    private static final RegisteredVehicle REGISTERED= new RegisteredVehicle(
            "ES-051", VehicleType.E_SCOOTER, "Xiaomi 4 Pro", "c1", "HUB-01", VehicleState.UNAVAILABLE, 0, null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private VehicleRegistrationService service;

    @Test
    void registeringAnswersCreatedWithTheVehicleWaitingForTelemetry() throws Exception {
        // Testa: que o registo de um veículo responde 201 com o veículo à espera da primeira telemetria.
        // Como: POST com o JSON de uma trotinete ES-051 e mock do VehicleRegistrationService a devolver o registo.
        // Espera: 201 Created, campos preenchidos, estado UNAVAILABLE, bateria 0 e sem lastReadingAt.
        given(service.register(NEW)).willReturn(REGISTERED);

        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("ES-051"))
                .andExpect(jsonPath("$.type").value("E_SCOOTER"))
                .andExpect(jsonPath("$.model").value("Xiaomi 4 Pro"))
                .andExpect(jsonPath("$.clientId").value("c1"))
                .andExpect(jsonPath("$.hubCode").value("HUB-01"))
                .andExpect(jsonPath("$.state").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.batteryPercent").value(0))
                .andExpect(jsonPath("$.lastReadingAt").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings= {
        "{\"code\":\"E\",\"type\":\"E_BIKE\",\"model\":\"M\",\"clientId\":\"c1\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB/1\",\"type\":\"E_BIKE\",\"model\":\"M\",\"clientId\":\"c1\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB+1\",\"type\":\"E_BIKE\",\"model\":\"M\",\"clientId\":\"c1\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB-123456789012345678\",\"type\":\"E_BIKE\",\"model\":\"M\",\"clientId\":\"c1\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB-1\",\"model\":\"M\",\"clientId\":\"c1\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB-1\",\"type\":\"CAR\",\"model\":\"M\",\"clientId\":\"c1\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB-1\",\"type\":\"E_BIKE\",\"model\":\" \",\"clientId\":\"c1\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB-1\",\"type\":\"E_BIKE\",\"model\":\"M\",\"hubCode\":\"HUB-01\"}",
        "{\"code\":\"EB-1\",\"type\":\"E_BIKE\",\"model\":\"M\",\"clientId\":\"c1\"}"
    })
    void invalidVehicleIsRejected(String body) throws Exception {
        // Testa: que pedidos de registo com código, tipo, modelo ou cliente inválidos são rejeitados.
        // Como: repete para cada JSON da lista (código curto, com barra, com mais, longo, sem tipo, tipo CAR, modelo vazio, sem clientId, sem hubCode).
        // Espera: 400 Bad Request em todos e o serviço nunca é chamado.
        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verify(service, never()).register(any());
    }

    @Test
    void duplicateIdentifierIsAConflict() throws Exception {
        // Testa: que um código de veículo já existente devolve 409 com mensagem própria.
        // Como: mock do serviço a lançar VehicleCodeTakenException para o pedido válido com o código es-051.
        // Espera: 409 Conflict com message "A vehicle with this identifier already exists".
        given(service.register(NEW)).willThrow(new VehicleCodeTakenException());

        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A vehicle with this identifier already exists"));
    }

    @Test
    void fullHubIsAConflict() throws Exception {
        // Testa: que registar num hub sem vagas devolve 409 com a mensagem de hub cheio.
        // Como: mock do serviço a lançar HubFullException para o pedido válido.
        // Espera: 409 Conflict com message "The hub has no free space".
        given(service.register(NEW)).willThrow(new HubFullException());

        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The hub has no free space"));
    }

    @Test
    void unknownClientOrHubIsABadRequestWithTheReason() throws Exception {
        // Testa: que um cliente ou hub desconhecido devolve 400 com o motivo vindo do serviço.
        // Como: mock do serviço a lançar InvalidVehicleException com a mensagem "Unknown hub".
        // Espera: 400 Bad Request com message "Unknown hub".
        given(service.register(NEW)).willThrow(new InvalidVehicleException("Unknown hub"));

        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown hub"));
    }

    @Test
    void registeredVehicleCanBeRead() throws Exception {
        // Testa: que um veículo registado pode ser consultado pelo código no endpoint de administração.
        // Como: mock do serviço a devolver o registo ES-051 para GET /api/admin/vehicles/ES-051.
        // Espera: 200 OK com model "Xiaomi 4 Pro".
        given(service.vehicle("ES-051")).willReturn(REGISTERED);

        mvc.perform(get("/api/admin/vehicles/ES-051"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("Xiaomi 4 Pro"));
    }

    @Test
    void unknownVehicleIsNotFound() throws Exception {
        // Testa: que consultar um veículo inexistente devolve 404 com mensagem própria.
        // Como: mock do serviço a lançar VehicleNotFoundException para o código ES-404.
        // Espera: 404 Not Found com message "Vehicle not found".
        given(service.vehicle("ES-404")).willThrow(new VehicleNotFoundException());

        mvc.perform(get("/api/admin/vehicles/ES-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Vehicle not found"));
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyAdminsRegisterVehicles() throws Exception {
        // Testa: que só o administrador pode registar veículos, e não um gestor de cliente.
        // Como: utilizador com o papel CLIENT_MANAGER faz um POST válido com token CSRF.
        // Espera: 403 Forbidden.
        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: que um pedido anónimo ao detalhe de um veículo é recusado.
        // Como: utilizador anónimo (@WithAnonymousUser) faz GET /api/admin/vehicles/ES-051.
        // Espera: 401 Unauthorized.
        mvc.perform(get("/api/admin/vehicles/ES-051")).andExpect(status().isUnauthorized());
    }
}
