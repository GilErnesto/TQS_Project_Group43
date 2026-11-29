package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.resident.ResidentService;

class UserVehicleServiceTest {

    private static final Vehicle PUBLIC_A= new Vehicle("A-1", VehicleState.AVAILABLE, 90, null, "A", false);
    private static final Vehicle RESIDENT_A= new Vehicle("A-2", VehicleState.AVAILABLE, 90, null, "A", true);
    private static final Vehicle PUBLIC_B= new Vehicle("B-1", VehicleState.AVAILABLE, 90, null, "B", false);
    private static final Vehicle RESIDENT_B= new Vehicle("B-2", VehicleState.AVAILABLE, 90, null, "B", true);

    private ResidentService residents;
    private UserVehicleService service;

    @BeforeEach
    void setUp() {
        var repository= new InMemoryVehicleRepository(0);
        for (var vehicle : new Vehicle[] {PUBLIC_A, RESIDENT_A, PUBLIC_B, RESIDENT_B}) {
            repository.save(vehicle);
        }
        var accounts= Mockito.mock(AccountRepository.class);
        given(accounts.findByEmail("emma@example.com"))
                .willReturn(Optional.of(new Account("u1", "Emma", "emma@example.com", "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(accounts.findByEmail("ghost@example.com")).willReturn(Optional.empty());
        residents= Mockito.mock(ResidentService.class);
        service= new UserVehicleService(repository, accounts, residents);
    }

    @Test
    void touristSeesOnlyTheNonResidentVehiclesOfThatClient() {
        given(residents.isApprovedResident("u1", "A")).willReturn(false);

        assertThat(service.vehicles("emma@example.com", "A")).containsExactly(PUBLIC_A);
    }

    @Test
    void approvedResidentOfThatClientAlsoSeesTheResidentOnlyVehicles() {
        given(residents.isApprovedResident("u1", "A")).willReturn(true);

        assertThat(service.vehicles("emma@example.com", "A")).containsExactlyInAnyOrder(PUBLIC_A, RESIDENT_A);
    }

    @Test
    void beingResidentOfAnotherClientDoesNotUnlockThisOne() {
        given(residents.isApprovedResident("u1", "A")).willReturn(false);
        given(residents.isApprovedResident("u1", "B")).willReturn(true);

        assertThat(service.vehicles("emma@example.com", "A")).containsExactly(PUBLIC_A);
        assertThat(service.vehicles("emma@example.com", "B")).containsExactlyInAnyOrder(PUBLIC_B, RESIDENT_B);
    }

    @Test
    void unknownClientHasNoVehicles() {
        assertThat(service.vehicles("emma@example.com", "zzz")).isEmpty();
    }

    @Test
    void unknownAccountIsDenied() {
        assertThatThrownBy(() -> service.vehicles("ghost@example.com", "A")).isInstanceOf(AccessDeniedException.class);
    }
}
