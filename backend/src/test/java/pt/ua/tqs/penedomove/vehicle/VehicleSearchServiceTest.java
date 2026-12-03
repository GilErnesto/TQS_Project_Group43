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
        permitEverything(CLIENT);
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                new AvailableVehicleRow("HUB-01", "Centro", null, "EB-001", VehicleType.E_BIKE, 90, CLIENT)));

        assertThat(service.search(EMAIL, ANYWHERE)).hasSize(1);
    }

    @Test
    void groupsVehiclesByHubKeepingTheRepositoryOrder() {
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
        var search= VehicleSearch.of("HUB-09", null, null, null);
        given(repository.available(search, MINIMUM_BATTERY)).willReturn(List.of());

        assertThat(service.search(EMAIL, search)).isEmpty();
    }

    @Test
    void aTouristDoesNotSeeResidentOnlyTypes() {
        scootersOnlyForResidents(CLIENT);
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT),
                row("HUB-01", "ES-001", VehicleType.E_SCOOTER, CLIENT)));

        assertThat(codesFound()).containsExactly("EB-001");
    }

    @Test
    void anApprovedResidentOfTheClientSeesResidentOnlyTypes() {
        scootersOnlyForResidents(CLIENT);
        given(residents.approvedClientIds(ACCOUNT_ID)).willReturn(Set.of(CLIENT));
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT),
                row("HUB-01", "ES-001", VehicleType.E_SCOOTER, CLIENT)));

        assertThat(codesFound()).containsExactly("EB-001", "ES-001");
    }

    @Test
    void beingAResidentOfAnotherClientDoesNotUnlockThisOne() {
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
        scootersOnlyForResidents(CLIENT);
        given(repository.available(ANYWHERE, MINIMUM_BATTERY)).willReturn(List.of(
                row("HUB-02", "ES-002", VehicleType.E_SCOOTER, CLIENT),
                row("HUB-01", "EB-001", VehicleType.E_BIKE, CLIENT)));

        assertThat(service.search(EMAIL, ANYWHERE)).extracting(HubAvailability::hubCode).containsExactly("HUB-01");
    }

    @Test
    void permittedTypesAreLookedUpOncePerClient() {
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
        assertThatThrownBy(() -> service.search("ghost@example.com", ANYWHERE))
                .isInstanceOf(AccessDeniedException.class);
    }
}
