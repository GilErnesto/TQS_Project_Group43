package pt.ua.tqs.penedomove.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.organisation.ClientRemoved;

class ClientRemovedListenerTest {

    private static final Account MANAGER= new Account(
            "m1", "Carlos", "carlos@a.com", "hash", Role.CLIENT_MANAGER, "c1", AccountStatus.ACTIVE);
    private static final Account PENDING_MANAGER= new Account(
            "m2", "Ana", "ana@a.com", null, Role.CLIENT_MANAGER, "c1", AccountStatus.PENDING_PASSWORD);
    private static final Account USER= new Account(
            "u1", "Emma", "emma@a.com", "hash", Role.USER, "c1", AccountStatus.ACTIVE);
    private static final Account FORMER_MANAGER= new Account(
            "m3", "Rita", "rita@a.com", "hash", Role.CLIENT_MANAGER, "c1", AccountStatus.DEACTIVATED);

    @Test
    void managersOfTheRemovedClientAreDeactivated() {
        var accounts= mock(AccountRepository.class);
        given(accounts.findByClientId("c1")).willReturn(List.of(MANAGER, PENDING_MANAGER, USER, FORMER_MANAGER));

        new ClientRemovedListener(accounts).on(new ClientRemoved("c1"));

        verify(accounts).replace(new Account(
                "m1", "Carlos", "carlos@a.com", "hash", Role.CLIENT_MANAGER, "c1", AccountStatus.DEACTIVATED));
        verify(accounts).replace(new Account(
                "m2", "Ana", "ana@a.com", null, Role.CLIENT_MANAGER, "c1", AccountStatus.DEACTIVATED));
    }

    @Test
    void otherAccountsAreLeftAlone() {
        var accounts= mock(AccountRepository.class);
        given(accounts.findByClientId("c1")).willReturn(List.of(USER, FORMER_MANAGER));

        new ClientRemovedListener(accounts).on(new ClientRemoved("c1"));

        verify(accounts, never()).replace(any());
    }
}
