package pt.ua.tqs.penedomove.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;
import pt.ua.tqs.penedomove.resident.ResidentRequest;
import pt.ua.tqs.penedomove.resident.ResidentService;
import pt.ua.tqs.penedomove.resident.ResidentStatus;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.kpi.ExportFormat;
import pt.ua.tqs.penedomove.kpi.KpiExport;
import pt.ua.tqs.penedomove.kpi.KpiExportService;
import pt.ua.tqs.penedomove.kpi.KpiPeriod;
import pt.ua.tqs.penedomove.kpi.SlaPeriod;
import pt.ua.tqs.penedomove.kpi.SlaReport;
import pt.ua.tqs.penedomove.kpi.SlaService;
import pt.ua.tqs.penedomove.kpi.SlaTargets;
import pt.ua.tqs.penedomove.kpi.TicketSla;
import pt.ua.tqs.penedomove.kpi.Usage;
import pt.ua.tqs.penedomove.kpi.UsageKpiService;
import pt.ua.tqs.penedomove.kpi.UsageKpis;
import pt.ua.tqs.penedomove.hub.Hub;
import pt.ua.tqs.penedomove.hub.HubRepository;
import pt.ua.tqs.penedomove.hub.Location;
import pt.ua.tqs.penedomove.vehicle.FleetFilter;
import pt.ua.tqs.penedomove.vehicle.FleetRow;
import pt.ua.tqs.penedomove.vehicle.RegisteredVehicle;
import pt.ua.tqs.penedomove.vehicle.VehicleRegistry;
import pt.ua.tqs.penedomove.vehicle.VehicleState;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class ClientBackofficeServiceTest {

    private static final Account MANAGER_A= new Account("m1", "Carlos", "carlos@a.com", "hash", Role.CLIENT_MANAGER, "A", AccountStatus.ACTIVE);
    private static final Account MANAGER_NONE= new Account("m2", "Nobody", "nobody@x.com", "hash", Role.CLIENT_MANAGER, null, AccountStatus.ACTIVE);
    private static final FleetRow ROW_A= new FleetRow(
            "A-1", VehicleType.E_BIKE, "Riese 3", VehicleState.AVAILABLE, 80, "HUB-A", "A", "Org A", null);
    private static final RegisteredVehicle VEHICLE_A= new RegisteredVehicle(
            "A-1", VehicleType.E_BIKE, "Riese 3", "A", "HUB-A", VehicleState.AVAILABLE, 80, null);
    private static final RegisteredVehicle VEHICLE_B= new RegisteredVehicle(
            "B-1", VehicleType.E_BIKE, "Riese 3", "B", "HUB-B", VehicleState.AVAILABLE, 80, null);
    private static final Hub HUB_A= new Hub("HUB-A", "A", "Centro", new Location(40.64, -8.65), 10, 1);
    private static final Hub HUB_B= new Hub("HUB-B", "B", "Praia", new Location(40.64, -8.75), 10, 1);
    private static final Account USER_A= new Account("u1", "Emma", "emma@a.com", "hash", Role.USER, "A", AccountStatus.ACTIVE);
    private static final Account RESIDENT= new Account("u3", "Marta", "marta@x.com", "hash", Role.USER, null, AccountStatus.ACTIVE);
    private static final Instant T= Instant.parse("2026-11-29T10:00:00Z");
    private static final ResidentRequest REQUEST= new ResidentRequest("r1", "u1", "A", ResidentStatus.PENDING, T);
    private static final Account USER_B= new Account("u2", "Rui", "rui@b.com", "hash", Role.USER, "B", AccountStatus.ACTIVE);

    private AccountRepository accounts;
    private VehicleRegistry vehicles;
    private HubRepository hubs;
    private ResidentService residents;
    private UsageKpiService kpis;
    private SlaService sla;
    private KpiExportService exports;
    private ClientBackofficeService service;

    @BeforeEach
    void setUp() {
        accounts= Mockito.mock(AccountRepository.class);
        vehicles= Mockito.mock(VehicleRegistry.class);
        hubs= Mockito.mock(HubRepository.class);
        residents= Mockito.mock(ResidentService.class);
        kpis= Mockito.mock(UsageKpiService.class);
        sla= Mockito.mock(SlaService.class);
        exports= Mockito.mock(KpiExportService.class);
        service= new ClientBackofficeService(accounts, vehicles, hubs, residents, kpis, sla, exports);
        given(accounts.findByEmail("carlos@a.com")).willReturn(Optional.of(MANAGER_A));
        given(accounts.findByEmail("nobody@x.com")).willReturn(Optional.of(MANAGER_NONE));
        given(accounts.findByEmail("ghost@x.com")).willReturn(Optional.empty());
        given(vehicles.fleet(new FleetFilter(Set.of(), Set.of(), Set.of("A"), Set.of()))).willReturn(List.of(ROW_A));
        given(vehicles.find("A-1")).willReturn(Optional.of(VEHICLE_A));
        given(vehicles.find("B-1")).willReturn(Optional.of(VEHICLE_B));
        given(hubs.findAll("A")).willReturn(List.of(HUB_A));
        given(hubs.find("HUB-A")).willReturn(Optional.of(HUB_A));
        given(hubs.find("HUB-B")).willReturn(Optional.of(HUB_B));
        given(accounts.findByClientId("A")).willReturn(List.of(MANAGER_A, USER_A));
        given(accounts.findById("u1")).willReturn(Optional.of(USER_A));
        given(accounts.findById("u2")).willReturn(Optional.of(USER_B));
    }

    @Test
    void managerSeesOnlyTheVehiclesOfTheirOrganisation() {
        assertThat(service.vehicles("carlos@a.com")).containsExactly(ROW_A);
    }

    @Test
    void managerSeesTheirOrganisationsVehicleById() {
        assertThat(service.vehicle("carlos@a.com", "a-1")).isEqualTo(VEHICLE_A);
    }

    @Test
    void anotherOrganisationsUnownedOrUnknownVehicleIsNotFound() {
        for (var id : new String[] {"B-1", "zzz"}) {
            assertThatThrownBy(() -> service.vehicle("carlos@a.com", id)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerSeesOnlyTheHubsOfTheirOrganisation() {
        assertThat(service.hubs("carlos@a.com")).containsExactly(HUB_A);
        assertThat(service.hub("carlos@a.com", "hub-a")).isEqualTo(HUB_A);
    }

    @Test
    void anotherOrganisationsOrUnknownHubIsNotFound() {
        for (var code : new String[] {"HUB-B", "HUB-404"}) {
            assertThatThrownBy(() -> service.hub("carlos@a.com", code)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerSeesOnlyTheUsersOfTheirOrganisation() {
        assertThat(service.users("carlos@a.com")).containsExactly(MANAGER_A, USER_A);
    }

    @Test
    void managerSeesTheirOrganisationsUserById() {
        assertThat(service.user("carlos@a.com", "u1")).isEqualTo(USER_A);
    }

    @Test
    void anotherOrganisationsOrUnknownUserIsNotFound() {
        for (var id : new String[] {"u2", "zzz"}) {
            assertThatThrownBy(() -> service.user("carlos@a.com", id)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerWithoutOrganisationIsDeniedEverything() {
        assertThatThrownBy(() -> service.vehicles("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.vehicle("nobody@x.com", "A-1")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.hubs("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.users("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.user("nobody@x.com", "u1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void unknownManagerAccountIsDenied() {
        assertThatThrownBy(() -> service.vehicles("ghost@x.com")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void usersAlsoIncludeApprovedResidentsWithoutDuplicates() {
        given(residents.approvedAccountIds("A")).willReturn(List.of("u3", "u1"));
        given(accounts.findById("u3")).willReturn(Optional.of(RESIDENT));

        assertThat(service.users("carlos@a.com")).containsExactly(MANAGER_A, USER_A, RESIDENT);
    }

    @Test
    void approvedResidentCanBeReadByIdButOtherOrganisationsUserStillCannot() {
        given(accounts.findById("u3")).willReturn(Optional.of(RESIDENT));
        given(residents.isApprovedResident("u3", "A")).willReturn(true);

        assertThat(service.user("carlos@a.com", "u3")).isEqualTo(RESIDENT);
        assertThatThrownBy(() -> service.user("carlos@a.com", "u2")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void residentRequestsOfTheOrganisationShowWhoAsked() {
        given(residents.requestsFor("A")).willReturn(List.of(REQUEST));

        assertThat(service.residentRequests("carlos@a.com")).containsExactly(
                new ResidentRequestView("r1", "u1", "Emma", "emma@a.com", ResidentStatus.PENDING, T));
    }

    @Test
    void approvingAndRejectingActOnTheManagersOrganisationOnly() {
        given(residents.approve("A", "r1")).willReturn(
                new ResidentRequest("r1", "u1", "A", ResidentStatus.APPROVED, T));
        given(residents.reject("A", "r1")).willReturn(
                new ResidentRequest("r1", "u1", "A", ResidentStatus.REJECTED, T));

        assertThat(service.approveResident("carlos@a.com", "r1").status()).isEqualTo(ResidentStatus.APPROVED);
        assertThat(service.rejectResident("carlos@a.com", "r1").status()).isEqualTo(ResidentStatus.REJECTED);
        verify(residents).approve("A", "r1");
        verify(residents).reject("A", "r1");
    }

    @Test
    void managerWithoutOrganisationCannotHandleResidentRequests() {
        assertThatThrownBy(() -> service.residentRequests("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.approveResident("nobody@x.com", "r1")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.rejectResident("nobody@x.com", "r1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void kpisAreComputedForTheManagersOrganisation() {
        var date= LocalDate.parse("2026-12-01");
        var usage= new UsageKpis(KpiPeriod.DAY, date, date, new Usage(0, 0, 0.0), List.of(), List.of());
        given(kpis.usage("A", KpiPeriod.DAY, date)).willReturn(usage);

        assertThat(service.kpis("carlos@a.com", KpiPeriod.DAY, date)).isSameAs(usage);
    }

    @Test
    void managerWithoutOrganisationGetsNoKpis() {
        assertThatThrownBy(() -> service.kpis("nobody@x.com", KpiPeriod.DAY, null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void slaIsReportedForTheManagersOrganisation() {
        var date= LocalDate.parse("2026-12-01");
        var report= new SlaReport(
                KpiPeriod.DAY, date, date, new SlaTargets(null, null), List.of(), new TicketSla(0, 0, null, false));
        given(sla.report("A", KpiPeriod.DAY, date)).willReturn(report);

        assertThat(service.sla("carlos@a.com", SlaPeriod.DAY, date)).isSameAs(report);
    }

    @Test
    void managerWithoutOrganisationGetsNoSla() {
        assertThatThrownBy(() -> service.sla("nobody@x.com", SlaPeriod.DAY, null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void exportIsForTheManagersOrganisation() {
        var file= new KpiExport("k.csv", "text/csv;charset=UTF-8", new byte[] {1});
        given(exports.export("A", KpiPeriod.MONTH, null, ExportFormat.CSV)).willReturn(file);

        assertThat(service.export("carlos@a.com", KpiPeriod.MONTH, null, ExportFormat.CSV)).isSameAs(file);
    }

    @Test
    void managerWithoutOrganisationCannotExport() {
        assertThatThrownBy(() -> service.export("nobody@x.com", KpiPeriod.DAY, null, ExportFormat.PDF))
                .isInstanceOf(AccessDeniedException.class);
    }
}
