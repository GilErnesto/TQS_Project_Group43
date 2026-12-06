package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.resident.ResidentService;

class VehicleSearchServiceTest {

    private static final int MINIMUM_BATTERY= 25;
    private static final String EMAIL= "marta@example.com";
    private static final String ACCOUNT_ID= "account-marta";
    private static final String CLIENT= "client-penedo";
    private static final String OTHER_CLIENT= "client-lousa";
    private static final VehicleSearch ANYWHERE= VehicleSearch.of(null, null, null, null);

    private VehicleSearchRepository repository;
    private VehiclePermissionRepository permissions;
    private ResidentService residents;
    private VehicleSearchService service;

    @BeforeEach
    void setUp() {
        repository= mock(VehicleSearchRepository.class);
        permissions= mock(VehiclePermissionRepository.class);
        residents= mock(ResidentService.class);
        var accounts= mock(AccountRepository.class);
        given(accounts.findByEmail(EMAIL)).willReturn(Optional.of(
                new Account(ACCOUNT_ID, "Marta", EMAIL, "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(residents.approvedClientIds(ACCOUNT_ID)).willReturn(Set.of());
        service= new VehicleSearchService(repository, permissions, accounts, residents, MINIMUM_BATTERY);
    }

    private void permitEverything(String clientId) {
        var all= Set.of(VehicleType.E_BIKE, VehicleType.E_SCOOTER);
        given(permissions.permittedTypes(clientId, UserProfile.TOURIST)).willReturn(all);
        given(permissions.permittedTypes(clientId, UserProfile.RESIDENT)).willReturn(all);
    }

    private void scootersOnlyForResidents(String clientId) {
        given(permissions.permittedTypes(clientId, UserProfile.TOURIST)).willReturn(Set.of(VehicleType.E_BIKE));
        given(permissions.permittedTypes(clientId, UserProfile.RESIDENT))
                .willReturn(Set.of(VehicleType.E_BIKE, VehicleType.E_SCOOTER));
    }

    private static AvailableVehicleRow row(String hub, String code, VehicleType type, String clientId) {
        return new AvailableVehicleRow(hub, "Hub " + hub, null, code, type, 80, clientId);
    }

    private List<String> codesFound() {
        return service.search(EMAIL, ANYWHERE).stream()
                .flatMap(hub -> hub.vehicles().stream())
                .map(AvailableVehicle::code)
                .toList();
    }

    @Test
    void usesTheConfiguredMinimumBattery() {
        // Testa: que o serviço pede ao repositório a bateria mínima configurada (25%).
        // Como: permite tudo a CLIENT; o repositório mockado devolve o E_BIKE EB-001 com bateria 90.
        // Espera: a pesquisa devolve uma lista com um único hub.
        permitEverything(CLIENT);
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                new AvailableVehicleRow("HUB-01", "Centro", null, "EB-001", VehicleType.E_BIKE, 90, CLIENT)));

        assertThat(service.search(EMAIL, ANYWHERE)).hasSize(1);
    }

    @Test
    void groupsVehiclesByHubKeepingTheRepositoryOrder() {
        // Testa: que os veículos são agrupados por hub, mantendo a ordem que o repositório devolveu.
        // Como: lat 40.64 e lon -8.65; o repositório devolve HUB-02 (ES-004, EB-002) e HUB-01 (EB-001).
        // Espera: dois hubs, HUB-02 (300 m) com ES-004 e EB-002 e depois HUB-01 (1200 m) com EB-001.
        permitEverything(CLIENT);
        var search= VehicleSearch.of(null, null, 40.64, -8.65);
        given(repository.available(search, MINIMUM_BATTERY)).willReturn(List.of(
                new AvailableVehicleRow("HUB-02", "Miradouro", 300L, "ES-004", VehicleType.E_SCOOTER, 95, CLIENT),
                new AvailableVehicleRow("HUB-02", "Miradouro", 300L, "EB-002", VehicleType.E_BIKE, 60, CLIENT),
                new AvailableVehicleRow("HUB-01", "Centro", 1200L, "EB-001", VehicleType.E_BIKE, 80, CLIENT)));

        assertThat(service.search(EMAIL, search)).containsExactly(
                new HubAvailability("HUB-02", "Miradouro", 300L, List.of(
                        new AvailableVehicle("ES-004", VehicleType.E_SCOOTER, 95),
                        new AvailableVehicle("EB-002", VehicleType.E_BIKE, 60))),
                new HubAvailability("HUB-01", "Centro", 1200L, List.of(
                        new AvailableVehicle("EB-001", VehicleType.E_BIKE, 80))));
    }

    @Test
    void noAvailableVehiclesMeansNoHubs() {
        // Testa: que sem veículos disponíveis a pesquisa não devolve hubs.
        // Como: pesquisa pelo hub HUB-09 e o repositório mockado devolve uma lista vazia.
        // Espera: o resultado do serviço está vazio.
        var search= VehicleSearch.of("HUB-09", null, null, null);
        given(repository.available(search, MINIMUM_BATTERY)).willReturn(List.of());

        assertThat(service.search(EMAIL, search)).isEmpty();
    }

    @Test
    void aTouristDoesNotSeeResidentOnlyTypes() {
        // Testa: que um turista não vê os tipos reservados a residentes, aqui os E_SCOOTER.
        // Como: scooters só para residentes; o repositório devolve EB-001 e ES-001; Marta não é residente.
        // Espera: os códigos encontrados são apenas EB-001.
        scootersOnlyForResidents(CLIENT);
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT),
                row("HUB-01", "ES-001", VehicleType.E_SCOOTER, CLIENT)));

        assertThat(codesFound()).containsExactly("EB-001");
    }

    @Test
    void anApprovedResidentOfTheClientSeesResidentOnlyTypes() {
        // Testa: que um residente aprovado do cliente também vê os tipos reservados a residentes.
        // Como: igual ao anterior, mas o serviço de residentes devolve CLIENT como aprovado de Marta.
        // Espera: os códigos encontrados são EB-001 e ES-001, por esta ordem.
        scootersOnlyForResidents(CLIENT);
        given(residents.approvedClientIds(ACCOUNT_ID)).willReturn(Set.of(CLIENT));
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT),
                row("HUB-01", "ES-001", VehicleType.E_SCOOTER, CLIENT)));

        assertThat(codesFound()).containsExactly("EB-001", "ES-001");
    }

    @Test
    void beingAResidentOfAnotherClientDoesNotUnlockThisOne() {
        // Testa: que ser residente aprovado de outro cliente não desbloqueia os scooters deste cliente.
        // Como: Marta só é residente aprovada de OTHER_CLIENT; o repositório devolve EB-001, ES-001 e ES-002.
        // Espera: os códigos encontrados são EB-001 e ES-002, sem ES-001.
        scootersOnlyForResidents(CLIENT);
        scootersOnlyForResidents(OTHER_CLIENT);
        given(residents.approvedClientIds(ACCOUNT_ID)).willReturn(Set.of(OTHER_CLIENT));
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT),
                row("HUB-01", "ES-001", VehicleType.E_SCOOTER, CLIENT),
                row("HUB-02", "ES-002", VehicleType.E_SCOOTER, OTHER_CLIENT)));

        assertThat(codesFound()).containsExactly("EB-001", "ES-002");
    }

    @Test
    void aHubLeftWithoutPermittedVehiclesIsNotShown() {
        // Testa: que um hub cujos veículos são todos de tipos não permitidos não aparece na resposta.
        // Como: Marta é turista de CLIENT; o repositório devolve ES-002 no HUB-02 e EB-001 no HUB-01.
        // Espera: só o hub HUB-01 aparece no resultado.
        scootersOnlyForResidents(CLIENT);
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-02", "ES-002", VehicleType.E_SCOOTER, CLIENT),
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT)));

        assertThat(service.search(EMAIL, ANYWHERE)).extracting(HubAvailability::hubCode).containsExactly("HUB-01");
    }

    @Test
    void permittedTypesAreLookedUpOncePerClient() {
        // Testa: que as permissões de tipos são consultadas uma vez por cliente, mesmo com vários veículos.
        // Como: permite tudo a CLIENT e OTHER_CLIENT; o repositório devolve quatro linhas de dois clientes.
        // Espera: permittedTypes uma vez por cliente, sem outras interações; approvedClientIds uma vez.
        permitEverything(CLIENT);
        permitEverything(OTHER_CLIENT);
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT),
                row("HUB-01", "ES-001", VehicleType.E_SCOOTER, CLIENT),
                row("HUB-02", "EB-002", VehicleType.E_BIKE, OTHER_CLIENT),
                row("HUB-03", "EB-003", VehicleType.E_BIKE, CLIENT)));

        service.search(EMAIL, ANYWHERE);

        verify(permissions, times(1)).permittedTypes(CLIENT, UserProfile.TOURIST);
        verify(permissions, times(1)).permittedTypes(OTHER_CLIENT, UserProfile.TOURIST);
        verifyNoMoreInteractions(permissions);
        verify(residents, times(1)).approvedClientIds(ACCOUNT_ID);
    }

    @Test
    void anUnknownAccountIsDenied() {
        // Testa: que uma pesquisa feita em nome de um e-mail sem conta é recusada.
        // Como: pesquisa como ghost@example.com, que não existe no repositório de contas mockado.
        // Espera: lança AccessDeniedException.
        assertThatThrownBy(() -> service.search("ghost@example.com", ANYWHERE))
                .isInstanceOf(AccessDeniedException.class);
    }
}
