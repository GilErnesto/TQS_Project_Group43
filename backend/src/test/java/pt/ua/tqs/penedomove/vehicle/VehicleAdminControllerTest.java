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
        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        verify(service, never()).register(any());
    }

    @Test
    void duplicateIdentifierIsAConflict() throws Exception {
        given(service.register(NEW)).willThrow(new VehicleCodeTakenException());

        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A vehicle with this identifier already exists"));
    }

    @Test
    void fullHubIsAConflict() throws Exception {
        given(service.register(NEW)).willThrow(new HubFullException());

        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The hub has no free space"));
    }

    @Test
    void unknownClientOrHubIsABadRequestWithTheReason() throws Exception {
        given(service.register(NEW)).willThrow(new InvalidVehicleException("Unknown hub"));

        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown hub"));
    }

    @Test
    void registeredVehicleCanBeRead() throws Exception {
        given(service.vehicle("ES-051")).willReturn(REGISTERED);

        mvc.perform(get("/api/admin/vehicles/ES-051"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("Xiaomi 4 Pro"));
    }

    @Test
    void unknownVehicleIsNotFound() throws Exception {
        given(service.vehicle("ES-404")).willThrow(new VehicleNotFoundException());

        mvc.perform(get("/api/admin/vehicles/ES-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Vehicle not found"));
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyAdminsRegisterVehicles() throws Exception {
        mvc.perform(post("/api/admin/vehicles").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/vehicles/ES-051")).andExpect(status().isUnauthorized());
    }
}
