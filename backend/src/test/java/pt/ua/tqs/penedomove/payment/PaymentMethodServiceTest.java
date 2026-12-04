package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Refused;

class PaymentMethodServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-04T10:00:00Z");
    private static final String EMAIL= "emma@a.com";
    private static final String ACCOUNT= "a1";
    private static final CardDetails CARD= new CardDetails("4242424242424242", 12, 2030, "123");
    private static final MbWayDetails MB_WAY= new MbWayDetails("912345000");
    private static final PaymentMethod CURRENT= new PaymentMethod(
            "pm-old", ACCOUNT, PaymentMethodType.CARD, "sim_pm_old", "Visa •••• 4242",
            Instant.parse("2026-11-01T10:00:00Z"));

    private PaymentMethodRepository methods;
    private PaymentGateway gateway;
    private PaymentMethodService service;

    @BeforeEach
    void setUp() {
        methods= mock(PaymentMethodRepository.class);
        gateway= mock(PaymentGateway.class);
        var accounts= mock(AccountRepository.class);
        given(accounts.findByEmail(EMAIL)).willReturn(Optional.of(
                new Account(ACCOUNT, "Emma", EMAIL, "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(methods.active(anyString())).willReturn(Optional.empty());
        service= new PaymentMethodService(methods, gateway, accounts, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void addingStoresOnlyTheGatewayReferenceAndLabel() {
        given(gateway.register(CARD)).willReturn(new Accepted("sim_pm_new", "Visa •••• 4242"));

        var created= service.register(EMAIL, CARD);

        var stored= ArgumentCaptor.forClass(PaymentMethod.class);
        verify(methods).add(stored.capture());
        assertThat(stored.getValue()).isEqualTo(created);
        assertThat(created.id()).isNotBlank();
        assertThat(created.accountId()).isEqualTo(ACCOUNT);
        assertThat(created.type()).isEqualTo(PaymentMethodType.CARD);
        assertThat(created.gatewayReference()).isEqualTo("sim_pm_new");
        assertThat(created.label()).isEqualTo("Visa •••• 4242");
        assertThat(created.createdAt()).isEqualTo(NOW);
        verify(methods, never()).markRemoved(anyString(), any());
        verify(gateway, never()).remove(anyString());
    }

    @Test
    void replacingRegistersTheNewMethodBeforeRemovingTheOldOne() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));
        given(gateway.register(MB_WAY)).willReturn(new Accepted("sim_pm_new", "MB WAY •••• 000"));

        var created= service.register(EMAIL, MB_WAY);

        assertThat(created.type()).isEqualTo(PaymentMethodType.MB_WAY);
        var order= inOrder(gateway, methods);
        order.verify(gateway).register(MB_WAY);
        order.verify(methods).markRemoved("pm-old", NOW);
        order.verify(methods).add(created);
        order.verify(gateway).remove("sim_pm_old");
    }

    @Test
    void refusalKeepsTheCurrentMethod() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));
        given(gateway.register(CARD)).willReturn(new Refused(RefusalReason.CARD_DECLINED));

        assertThatThrownBy(() -> service.register(EMAIL, CARD))
                .isInstanceOfSatisfying(PaymentMethodRefusedException.class,
                        e -> assertThat(e.reason()).isEqualTo(RefusalReason.CARD_DECLINED))
                .hasMessage("The card was declined by the payment sandbox.");

        verify(methods, never()).markRemoved(anyString(), any());
        verify(methods, never()).add(any());
        verify(gateway, never()).remove(anyString());
    }

    @Test
    void currentIsTheActiveMethod() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));

        assertThat(service.current(EMAIL)).contains(CURRENT);
    }

    @Test
    void currentIsEmptyWithoutAMethod() {
        assertThat(service.current(EMAIL)).isEmpty();
    }

    @Test
    void removingMarksTheMethodRemovedAndRemovesItFromTheGateway() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));

        service.remove(EMAIL);

        verify(methods).markRemoved("pm-old", NOW);
        verify(gateway).remove("sim_pm_old");
    }

    @Test
    void removingWithoutAMethodDoesNothing() {
        service.remove(EMAIL);

        verify(methods, never()).markRemoved(anyString(), any());
        verify(gateway, never()).remove(anyString());
    }

    @Test
    void accountWithAnActiveMethodHasAValidPaymentMethod() {
        given(methods.active(ACCOUNT)).willReturn(Optional.of(CURRENT));

        assertThat(service.hasValidPaymentMethod(ACCOUNT)).isTrue();
    }

    @Test
    void accountWithoutAnActiveMethodHasNoValidPaymentMethod() {
        assertThat(service.hasValidPaymentMethod(ACCOUNT)).isFalse();
    }

    @Test
    void unknownAccountIsAnError() {
        assertThatThrownBy(() -> service.current("ghost@a.com")).isInstanceOf(IllegalStateException.class);
    }
}
