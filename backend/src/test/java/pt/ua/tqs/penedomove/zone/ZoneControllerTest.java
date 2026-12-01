package pt.ua.tqs.penedomove.zone;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(ZoneController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles= "ADMIN")
class ZoneControllerTest {

    private static final String AREA_JSON= "{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[1,0],[1,1],[0,1],[0,0]]]}";
    private static final JsonNode AREA= JsonMapper.builder().build().readTree(AREA_JSON);
    private static final Zone ZONE= new Zone("z1", "c1", "Centro", AREA);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ZoneAdministrationService service;

    @Test
    void creatingAZoneAnswersCreatedWithItsGeoJson() throws Exception {
        given(service.create(new NewZone("c1", "Centro", AREA))).willReturn(ZONE);

        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\"Centro\",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("z1"))
                .andExpect(jsonPath("$.clientId").value("c1"))
                .andExpect(jsonPath("$.name").value("Centro"))
                .andExpect(jsonPath("$.area.type").value("Polygon"));
    }

    @Test
    void zoneNeedsClientNameAndArea() throws Exception {
        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Centro\",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\" \",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\"Centro\"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).create(any());
    }

    @Test
    void invalidAreaOrClientIsABadRequestWithTheReason() throws Exception {
        given(service.create(any())).willThrow(new InvalidZoneException("Unknown client"));

        mvc.perform(post("/api/admin/zones").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\":\"c1\",\"name\":\"Centro\",\"area\":" + AREA_JSON + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown client"));
    }

    @Test
    void listsTheZonesOfAClient() throws Exception {
        given(service.zones("c1")).willReturn(List.of(ZONE));

        mvc.perform(get("/api/admin/zones").param("clientId", "c1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("z1"));
    }

    @Test
    void removingAnswersNoContentOrNotFound() throws Exception {
        willThrow(new ZoneNotFoundException()).given(service).remove("ghost");

        mvc.perform(delete("/api/admin/zones/z1").with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/zones/ghost").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Zone not found"));
        verify(service).remove("z1");
    }

    @Test
    @WithMockUser(roles= "CLIENT_MANAGER")
    void onlyAdminsManageZones() throws Exception {
        mvc.perform(get("/api/admin/zones").param("clientId", "c1")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        mvc.perform(get("/api/admin/zones").param("clientId", "c1")).andExpect(status().isUnauthorized());
    }
}
