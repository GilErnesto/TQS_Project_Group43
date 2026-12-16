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
import pt.ua.tqs.penedomove.maintenance.ClientTicket;
import pt.ua.tqs.penedomove.maintenance.ClientTicketDetail;
import pt.ua.tqs.penedomove.maintenance.OrganisationTickets;
import pt.ua.tqs.penedomove.maintenance.Severity;
import pt.ua.tqs.penedomove.maintenance.TicketStatus;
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
            "A-1", VehicleType.E_BIKE, "Riese 3", VehicleState.AVAILABLE, 80, "HUB-A", "A", "Org A", null, null);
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
    private OrganisationTickets tickets;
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
        tickets= Mockito.mock(OrganisationTickets.class);
        service= new ClientBackofficeService(accounts, vehicles, hubs, residents, kpis, sla, exports, tickets);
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
        // Testa: o serviço devolve só os veículos da organização do gestor.
        // Como: o mock do VehicleRegistry responde só ao filtro da organização A com a linha ROW_A.
        // Espera: a lista de veículos contém exatamente ROW_A.
        assertThat(service.vehicles("carlos@a.com")).containsExactly(ROW_A);
    }

    @Test
    void managerSeesTheirOrganisationsVehicleById() {
        // Testa: o gestor obtém um veículo da sua organização pelo id, mesmo em minúsculas.
        // Como: chama service.vehicle com carlos@a.com e o id a-1, que o registo resolve como A-1.
        // Espera: devolve VEHICLE_A.
        assertThat(service.vehicle("carlos@a.com", "a-1")).isEqualTo(VEHICLE_A);
    }

    @Test
    void anotherOrganisationsUnownedOrUnknownVehicleIsNotFound() {
        // Testa: um veículo de outra organização ou inexistente é tratado como não encontrado.
        // Como: percorre os ids B-1 (de outra organização) e zzz (desconhecido) e chama service.vehicle para cada um.
        // Espera: ResourceNotFoundException nos dois casos.
        for (var id : new String[] {"B-1", "zzz"}) {
            assertThatThrownBy(() -> service.vehicle("carlos@a.com", id)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerSeesOnlyTheHubsOfTheirOrganisation() {
        // Testa: o gestor vê só os hubs da sua organização e encontra o hub pelo código em minúsculas.
        // Como: chama service.hubs e depois service.hub com hub-a, usando os mocks de HubRepository.
        // Espera: a lista contém exatamente HUB_A e o hub pedido é HUB_A.
        assertThat(service.hubs("carlos@a.com")).containsExactly(HUB_A);
        assertThat(service.hub("carlos@a.com", "hub-a")).isEqualTo(HUB_A);
    }

    @Test
    void anotherOrganisationsOrUnknownHubIsNotFound() {
        // Testa: um hub de outra organização ou inexistente dá ResourceNotFoundException.
        // Como: percorre os códigos HUB-B (de outra organização) e HUB-404 e chama service.hub para cada um.
        // Espera: ResourceNotFoundException nos dois casos.
        for (var code : new String[] {"HUB-B", "HUB-404"}) {
            assertThatThrownBy(() -> service.hub("carlos@a.com", code)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerSeesOnlyTheUsersOfTheirOrganisation() {
        // Testa: a lista de utilizadores contém só as contas da organização do gestor.
        // Como: o mock accounts.findByClientId("A") devolve o gestor e a Emma, e chama service.users.
        // Espera: a lista contém exatamente MANAGER_A e USER_A, por esta ordem.
        assertThat(service.users("carlos@a.com")).containsExactly(MANAGER_A, USER_A);
    }

    @Test
    void managerSeesTheirOrganisationsUserById() {
        // Testa: o gestor vê um utilizador da sua organização pelo id.
        // Como: chama service.user com carlos@a.com e o id u1, a Emma da organização A.
        // Espera: devolve USER_A.
        assertThat(service.user("carlos@a.com", "u1")).isEqualTo(USER_A);
    }

    @Test
    void anotherOrganisationsOrUnknownUserIsNotFound() {
        // Testa: um utilizador de outra organização ou desconhecido dá ResourceNotFoundException.
        // Como: percorre os ids u2 (organização B) e zzz e chama service.user para cada um.
        // Espera: ResourceNotFoundException nos dois casos.
        for (var id : new String[] {"u2", "zzz"}) {
            assertThatThrownBy(() -> service.user("carlos@a.com", id)).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Test
    void managerWithoutOrganisationIsDeniedEverything() {
        // Testa: um gestor sem organização é recusado em todas as operações de leitura.
        // Como: com o gestor nobody@x.com, sem cliente, chama vehicles, vehicle, hubs, users e user, uma a uma.
        // Espera: AccessDeniedException em todas as chamadas.
        assertThatThrownBy(() -> service.vehicles("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.vehicle("nobody@x.com", "A-1")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.hubs("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.users("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.user("nobody@x.com", "u1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void unknownManagerAccountIsDenied() {
        // Testa: um email sem conta de gestor é recusado.
        // Como: o mock de accounts.findByEmail devolve vazio para ghost@x.com e chama service.vehicles.
        // Espera: AccessDeniedException.
        assertThatThrownBy(() -> service.vehicles("ghost@x.com")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void usersAlsoIncludeApprovedResidentsWithoutDuplicates() {
        // Testa: a lista de utilizadores inclui os residentes aprovados sem duplicar contas já listadas.
        // Como: residents.approvedAccountIds devolve u3 e u1 (já da organização); chama service.users.
        // Espera: a lista contém MANAGER_A, USER_A e RESIDENT, sem repetições.
        given(residents.approvedAccountIds("A")).willReturn(List.of("u3", "u1"));
        given(accounts.findById("u3")).willReturn(Optional.of(RESIDENT));

        assertThat(service.users("carlos@a.com")).containsExactly(MANAGER_A, USER_A, RESIDENT);
    }

    @Test
    void approvedResidentCanBeReadByIdButOtherOrganisationsUserStillCannot() {
        // Testa: um residente aprovado pode ser lido pelo id, mas um utilizador de outra organização não.
        // Como: o mock isApprovedResident devolve true para u3 na organização A; chama service.user com u3 e u2.
        // Espera: devolve RESIDENT para u3 e ResourceNotFoundException para u2.
        given(accounts.findById("u3")).willReturn(Optional.of(RESIDENT));
        given(residents.isApprovedResident("u3", "A")).willReturn(true);

        assertThat(service.user("carlos@a.com", "u3")).isEqualTo(RESIDENT);
        assertThatThrownBy(() -> service.user("carlos@a.com", "u2")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void residentRequestsOfTheOrganisationShowWhoAsked() {
        // Testa: os pedidos de residente da organização mostram quem pediu.
        // Como: o mock residents.requestsFor("A") devolve REQUEST (Emma, PENDING) e chama service.residentRequests.
        // Espera: a lista contém uma ResidentRequestView com id r1, nome Emma, email e estado PENDING.
        given(residents.requestsFor("A")).willReturn(List.of(REQUEST));

        assertThat(service.residentRequests("carlos@a.com")).containsExactly(
                new ResidentRequestView("r1", "u1", "Emma", "emma@a.com", ResidentStatus.PENDING, T));
    }

    @Test
    void approvingAndRejectingActOnTheManagersOrganisationOnly() {
        // Testa: aprovar e rejeitar atuam só na organização do gestor e devolvem o estado certo.
        // Como: os mocks de residents devolvem os pedidos APPROVED e REJECTED para A e r1; chama approve e reject.
        // Espera: os estados são APPROVED e REJECTED, e approve("A", "r1") e reject("A", "r1") foram chamados.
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
        // Testa: um gestor sem organização não consegue listar nem decidir pedidos de residente.
        // Como: com nobody@x.com chama residentRequests, approveResident e rejectResident.
        // Espera: AccessDeniedException nas três chamadas.
        assertThatThrownBy(() -> service.residentRequests("nobody@x.com")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.approveResident("nobody@x.com", "r1")).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.rejectResident("nobody@x.com", "r1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void kpisAreComputedForTheManagersOrganisation() {
        // Testa: os KPI são calculados para a organização do gestor e devolvidos tal como vêm do serviço.
        // Como: o mock kpis.usage("A", DAY, 2026-12-01) devolve um UsageKpis vazio; chama service.kpis.
        // Espera: o resultado é a mesma instância devolvida pelo mock (isSameAs).
        var date= LocalDate.parse("2026-12-01");
        var usage= new UsageKpis(KpiPeriod.DAY, date, date, new Usage(0, 0, 0.0), List.of(), List.of());
        given(kpis.usage("A", KpiPeriod.DAY, date)).willReturn(usage);

        assertThat(service.kpis("carlos@a.com", KpiPeriod.DAY, date)).isSameAs(usage);
    }

    @Test
    void managerWithoutOrganisationGetsNoKpis() {
        // Testa: um gestor sem organização não recebe KPI.
        // Como: com nobody@x.com chama service.kpis para DAY sem data.
        // Espera: AccessDeniedException.
        assertThatThrownBy(() -> service.kpis("nobody@x.com", KpiPeriod.DAY, null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void slaIsReportedForTheManagersOrganisation() {
        // Testa: o SLA é pedido para a organização do gestor e devolvido tal como vem do serviço.
        // Como: o mock sla.report("A", DAY, 2026-12-01) devolve um SlaReport vazio; chama service.sla com DAY.
        // Espera: o resultado é a mesma instância devolvida pelo mock (isSameAs).
        var date= LocalDate.parse("2026-12-01");
        var report= new SlaReport(
                KpiPeriod.DAY, date, date, new SlaTargets(null, null), List.of(), new TicketSla(0, 0, null, false));
        given(sla.report("A", KpiPeriod.DAY, date)).willReturn(report);

        assertThat(service.sla("carlos@a.com", SlaPeriod.DAY, date)).isSameAs(report);
    }

    @Test
    void managerWithoutOrganisationGetsNoSla() {
        // Testa: um gestor sem organização não recebe o SLA.
        // Como: com nobody@x.com chama service.sla para DAY sem data.
        // Espera: AccessDeniedException.
        assertThatThrownBy(() -> service.sla("nobody@x.com", SlaPeriod.DAY, null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void exportIsForTheManagersOrganisation() {
        // Testa: a exportação é pedida para a organização do gestor e devolve o ficheiro do serviço.
        // Como: o mock exports.export("A", MONTH, null, CSV) devolve o ficheiro k.csv; chama service.export.
        // Espera: o resultado é a mesma instância do ficheiro (isSameAs).
        var file= new KpiExport("k.csv", "text/csv;charset=UTF-8", new byte[] {1});
        given(exports.export("A", KpiPeriod.MONTH, null, ExportFormat.CSV)).willReturn(file);

        assertThat(service.export("carlos@a.com", KpiPeriod.MONTH, null, ExportFormat.CSV)).isSameAs(file);
    }

    @Test
    void managerWithoutOrganisationCannotExport() {
        // Testa: um gestor sem organização não pode exportar KPI.
        // Como: com nobody@x.com chama service.export para DAY em PDF.
        // Espera: AccessDeniedException.
        assertThatThrownBy(() -> service.export("nobody@x.com", KpiPeriod.DAY, null, ExportFormat.PDF))
                .isInstanceOf(AccessDeniedException.class);
    }

    private static final ClientTicket TICKET= new ClientTicket("t1", "A-1", "HUB-A", "BRAKE", Severity.BLOCKING,
            TicketStatus.OPEN, T, T.plusSeconds(86400), null, null);
    private static final ClientTicketDetail TICKET_DETAIL= new ClientTicketDetail("t1", "A-1", "HUB-A", "BRAKE",
            Severity.BLOCKING, TicketStatus.CLOSED, T, T.plusSeconds(86400), T.plusSeconds(3600), true,
            "Replaced the pads", "Worn out by use");

    @Test
    void managerSeesOnlyTheTicketsOfTheirOrganisation() {
        // Testa: US10.6 AC1, os tickets são pedidos para a organização do gestor.
        // Como: o mock OrganisationTickets só responde à organização A; chama service.tickets sem filtro e com o filtro OPEN.
        // Espera: a lista tem exatamente o ticket da organização A, nos dois casos, e o filtro chega ao serviço de tickets.
        given(tickets.list("A", Set.of())).willReturn(List.of(TICKET));
        given(tickets.list("A", Set.of(TicketStatus.OPEN))).willReturn(List.of(TICKET));

        assertThat(service.tickets("carlos@a.com", Set.of())).containsExactly(TICKET);
        assertThat(service.tickets("carlos@a.com", Set.of(TicketStatus.OPEN))).containsExactly(TICKET);
    }

    @Test
    void managerSeesTheDetailOfATicketOfTheirOrganisation() {
        // Testa: o detalhe de um ticket da organização.
        // Como: o mock devolve o detalhe de t1 para a organização A.
        // Espera: service.ticket devolve esse detalhe.
        given(tickets.find("A", "t1")).willReturn(Optional.of(TICKET_DETAIL));

        assertThat(service.ticket("carlos@a.com", "t1")).isEqualTo(TICKET_DETAIL);
    }

    @Test
    void ticketOfAnotherOrganisationOrUnknownIsNotFound() {
        // Testa: um ticket que não é da organização, ou que não existe, é tratado como não encontrado.
        // Como: o serviço de tickets não encontra t9 na organização A.
        // Espera: ResourceNotFoundException.
        given(tickets.find("A", "t9")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.ticket("carlos@a.com", "t9")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void managerWithoutOrganisationCannotSeeTickets() {
        // Testa: um gestor sem organização não vê tickets.
        // Como: com nobody@x.com chama service.tickets e service.ticket.
        // Espera: AccessDeniedException nos dois.
        assertThatThrownBy(() -> service.tickets("nobody@x.com", Set.of())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.ticket("nobody@x.com", "t1")).isInstanceOf(AccessDeniedException.class);
    }
}
