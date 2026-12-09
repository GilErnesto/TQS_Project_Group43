package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;

class ChargeServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-09T10:00:00Z");
    private static final String EMAIL= "emma@a.com";
    private static final String ACCOUNT= "a1";
    private static final Charge TRIP_CHARGE= new Charge("c1", ChargeKind.TRIP, "t1", null, new BigDecimal("4.50"),
            ChargeStatus.PENDING, Instant.parse("2026-12-09T09:40:00Z"), Instant.parse("2026-12-09T10:10:00Z"));
    private static final PaymentMethod METHOD= new PaymentMethod("pm1", ACCOUNT, PaymentMethodType.CARD, "sim_pm_1",
            "Visa •••• 4242", Instant.parse("2026-11-01T10:00:00Z"));

    private ChargeRepository charges;
    private PaymentMethodRepository methods;
    private PaymentGateway gateway;
    private ChargeService service;

    @BeforeEach
    void setUp() {
        charges= mock(ChargeRepository.class);
        methods= mock(PaymentMethodRepository.class);
        gateway= mock(PaymentGateway.class);
        var accounts= mock(AccountRepository.class);
        given(accounts.findByEmail(EMAIL)).willReturn(Optional.of(
                new Account(ACCOUNT, "Emma", EMAIL, "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(charges.lockOpen(ACCOUNT, "c1")).willReturn(Optional.of(TRIP_CHARGE));
        given(methods.active(ACCOUNT)).willReturn(Optional.of(METHOD));
        service= new ChargeService(charges, methods, gateway, accounts, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void openChargesAreTheOnesOfTheLoggedInUser() {
        // Testa: listar o que o utilizador ainda tem por pagar.
        // Como: o repositório devolve uma cobrança em aberto para a conta do email.
        // Espera: o serviço devolve essa cobrança.
        given(charges.open(ACCOUNT)).willReturn(List.of(TRIP_CHARGE));

        assertThat(service.open(EMAIL)).containsExactly(TRIP_CHARGE);
    }

    @Test
    void payingChargesTheCurrentMethodAndSettlesTheCharge() {
        // Testa: pagar uma cobrança em aberto com o método atual.
        // Como: o gateway aceita a cobrança de 4.50 €.
        // Espera: tentativa SUCCEEDED com a referência do gateway, cobrança marcada como paga e devolvida como PAID.
        given(gateway.charge("sim_pm_1", new BigDecimal("4.50"))).willReturn(new GatewayCharge.Paid("sim_ch_1"));

        var paid= service.pay(EMAIL, "c1");

        verify(charges).addAttempt("c1", "pm1", "sim_ch_1", true, NOW);
        verify(charges).markPaid("c1", NOW);
        assertThat(paid.status()).isEqualTo(ChargeStatus.PAID);
        assertThat(paid.amount()).isEqualByComparingTo("4.50");
    }

    @Test
    void aDeclinedPaymentKeepsTheChargeOpenAndRecordsTheAttempt() {
        // Testa: o fornecedor recusa a cobrança.
        // Como: o gateway responde Declined.
        // Espera: 422 com mensagem fixa, tentativa REFUSED guardada e a cobrança continua por pagar.
        given(gateway.charge(anyString(), any())).willReturn(new GatewayCharge.Declined());

        assertThatThrownBy(() -> service.pay(EMAIL, "c1"))
                .isInstanceOfSatisfying(ChargeException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
                    assertThat(e).hasMessage("The payment was refused. Try again or change the payment method.");
                });

        verify(charges).addAttempt("c1", "pm1", null, false, NOW);
        verify(charges, never()).markPaid(anyString(), any());
    }

    @Test
    void payingWithoutAPaymentMethodIsAConflictAndNothingIsCharged() {
        // Testa: pagar sem método de pagamento.
        // Como: o utilizador não tem método ativo.
        // Espera: 409 com a mensagem que o frontend usa para abrir o formulário, sem tocar no gateway.
        given(methods.active(ACCOUNT)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.pay(EMAIL, "c1"))
                .isInstanceOfSatisfying(ChargeException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e).hasMessage("Add a payment method before paying.");
                });

        verify(gateway, never()).charge(anyString(), any());
    }

    @Test
    void aChargeThatIsNotOpenOrNotTheUsersIsNotFound() {
        // Testa: pagar uma cobrança que não existe, já está paga ou é de outra conta.
        // Como: o repositório não devolve a cobrança em aberto desta conta.
        // Espera: 404 e nenhuma cobrança no gateway.
        given(charges.lockOpen(ACCOUNT, "c9")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.pay(EMAIL, "c9"))
                .isInstanceOfSatisfying(ChargeException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e).hasMessage("There is no charge to pay with this id.");
                });

        verify(gateway, never()).charge(anyString(), any());
    }
}
