package pt.ua.tqs.penedomove.client;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.kpi.ExportFormat;
import pt.ua.tqs.penedomove.kpi.HubKpi;
import pt.ua.tqs.penedomove.kpi.KpiExport;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;
import pt.ua.tqs.penedomove.kpi.Usage;
import pt.ua.tqs.penedomove.kpi.UsageKpis;
import pt.ua.tqs.penedomove.kpi.VehicleTypeKpi;
import pt.ua.tqs.penedomove.security.SecurityConfig;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

@WebMvcTest(ClientKpiController.class)
@Import(SecurityConfig.class)
@WithMockUser(username= "carlos@a.com", roles= "CLIENT_MANAGER")
class ClientKpiControllerTest {

    private static final UsageKpis KPIS= new UsageKpis(
            KpiPeriod.WEEK,
            LocalDate.parse("2026-11-30"),
            LocalDate.parse("2026-12-06"),
            new Usage(12, 340, 0.08),
            List.of(new HubKpi("HUB-01", "Centro", 12, 340, 0.1)),
            List.of(new VehicleTypeKpi(VehicleType.E_BIKE, 12, 340, 0.08)));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientBackofficeService service;

    @Test
    void showsTripsTimeAndUtilizationInTotalPerHubAndPerType() throws Exception {
        // Testa: o endpoint de KPI devolve viagens, minutos e taxa de utilização no total, por hub e por tipo.
        // Como: mocka service.kpis para WEEK e data 2026-12-01 com KPIS e faz GET com period e date.
        // Espera: 200 com from, to, total, byHub[0] e byVehicleType[0] com os valores mockados.
        given(service.kpis("carlos@a.com", KpiPeriod.WEEK, LocalDate.parse("2026-12-01"))).willReturn(KPIS);

        mvc.perform(get("/api/client/kpis").param("period", "WEEK").param("date", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period").value("WEEK"))
                .andExpect(jsonPath("$.from").value("2026-11-30"))
                .andExpect(jsonPath("$.to").value("2026-12-06"))
                .andExpect(jsonPath("$.total.trips").value(12))
                .andExpect(jsonPath("$.total.minutesInUse").value(340))
                .andExpect(jsonPath("$.total.utilizationRate").value(0.08))
                .andExpect(jsonPath("$.byHub[0].hubCode").value("HUB-01"))
                .andExpect(jsonPath("$.byHub[0].hubName").value("Centro"))
                .andExpect(jsonPath("$.byHub[0].trips").value(12))
                .andExpect(jsonPath("$.byHub[0].minutesInUse").value(340))
                .andExpect(jsonPath("$.byHub[0].utilizationRate").value(0.1))
                .andExpect(jsonPath("$.byVehicleType[0].vehicleType").value("E_BIKE"))
                .andExpect(jsonPath("$.byVehicleType[0].trips").value(12))
                .andExpect(jsonPath("$.byVehicleType[0].minutesInUse").value(340))
                .andExpect(jsonPath("$.byVehicleType[0].utilizationRate").value(0.08));
    }

    @Test
    void dateIsOptional() throws Exception {
        // Testa: o parâmetro date dos KPI é opcional.
        // Como: mocka service.kpis para DAY com data null e faz GET só com period=DAY.
        // Espera: 200.
        given(service.kpis("carlos@a.com", KpiPeriod.DAY, null)).willReturn(KPIS);

        mvc.perform(get("/api/client/kpis").param("period", "DAY")).andExpect(status().isOk());
    }

    @Test
    void periodIsRequired() throws Exception {
        // Testa: os KPI exigem o parâmetro period e não chegam ao serviço sem ele.
        // Como: faz GET sem parâmetros e depois verifica com Mockito que service.kpis nunca foi chamado.
        // Espera: 400 e nenhuma chamada a service.kpis.
        mvc.perform(get("/api/client/kpis")).andExpect(status().isBadRequest());

        verify(service, never()).kpis(any(), any(), any());
    }

    @Test
    void unknownPeriodIsRejected() throws Exception {
        // Testa: um período desconhecido é rejeitado.
        // Como: faz GET a /api/client/kpis com period=YEAR.
        // Espera: 400.
        mvc.perform(get("/api/client/kpis").param("period", "YEAR")).andExpect(status().isBadRequest());
    }

    @Test
    void malformedDateIsRejected() throws Exception {
        // Testa: uma data mal formatada é rejeitada.
        // Como: faz GET com period=DAY e date=01-12-2026, em vez do formato ISO aaaa-mm-dd.
        // Espera: 400.
        mvc.perform(get("/api/client/kpis").param("period", "DAY").param("date", "01-12-2026"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles= "USER")
    void otherRolesAreForbidden() throws Exception {
        // Testa: um utilizador com papel USER não acede aos KPI.
        // Como: a anotação @WithMockUser define o papel USER e faz GET com period=DAY.
        // Espera: 403.
        mvc.perform(get("/api/client/kpis").param("period", "DAY")).andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void anonymousGetsUnauthorized() throws Exception {
        // Testa: um pedido anónimo aos KPI é recusado.
        // Como: a anotação @WithAnonymousUser simula um utilizador anónimo e faz GET com period=DAY.
        // Espera: 401.
        mvc.perform(get("/api/client/kpis").param("period", "DAY")).andExpect(status().isUnauthorized());
    }

    @Test
    void exportDownloadsTheFileAsAnAttachment() throws Exception {
        // Testa: a exportação devolve o ficheiro como anexo, com o nome, o tipo e os bytes certos.
        // Como: mocka service.export para WEEK, 2026-12-01 e CSV com bytes "csv" e faz GET a /api/client/kpis/export.
        // Espera: 200, Content-Disposition attachment com o nome do ficheiro, tipo text/csv e os bytes iguais.
        var csv= "csv".getBytes();
        given(service.export("carlos@a.com", KpiPeriod.WEEK, LocalDate.parse("2026-12-01"), ExportFormat.CSV))
                .willReturn(new KpiExport("penedomove-kpis-2026-11-30-2026-12-06.csv", "text/csv;charset=UTF-8", csv));

        mvc.perform(get("/api/client/kpis/export")
                        .param("period", "WEEK").param("date", "2026-12-01").param("format", "CSV"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"penedomove-kpis-2026-11-30-2026-12-06.csv\""))
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(content().bytes(csv));
    }

    @Test
    void exportAcceptsMonthAndAMissingDate() throws Exception {
        // Testa: a exportação aceita o período MONTH e dispensa a data.
        // Como: mocka service.export para MONTH sem data e PDF com um byte e faz GET com period=MONTH e format=PDF.
        // Espera: 200 com tipo application/pdf.
        given(service.export("carlos@a.com", KpiPeriod.MONTH, null, ExportFormat.PDF))
                .willReturn(new KpiExport("penedomove-kpis.pdf", "application/pdf", new byte[] {1}));

        mvc.perform(get("/api/client/kpis/export").param("period", "MONTH").param("format", "PDF"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"));
    }

    @Test
    void exportNeedsAKnownFormat() throws Exception {
        // Testa: a exportação exige um formato conhecido.
        // Como: faz GET à exportação sem format e depois com format=XLSX.
        // Espera: 400 nos dois pedidos.
        mvc.perform(get("/api/client/kpis/export").param("period", "DAY")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/client/kpis/export").param("period", "DAY").param("format", "XLSX"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles= "ADMIN")
    void exportIsOnlyForClientManagers() throws Exception {
        // Testa: só o CLIENT_MANAGER pode exportar os KPI.
        // Como: a anotação @WithMockUser define o papel ADMIN e faz GET à exportação em CSV.
        // Espera: 403.
        mvc.perform(get("/api/client/kpis/export").param("period", "DAY").param("format", "CSV"))
                .andExpect(status().isForbidden());
    }
}
