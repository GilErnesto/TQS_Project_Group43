package pt.ua.tqs.penedomove.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;

class ChargeServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-09T10:00:00Z");
    private static final String EMAIL= "emma@a.com";
    private static final String ACCOUNT= "a1";
    private static final String CHARGE= "00000000-0000-0000-0000-0000000000c1";
    private static final String OTHERS= "00000000-0000-0000-0000-0000000000c2";
    private static final String PAID_ONE= "00000000-0000-0000-0000-0000000000c3";
    private static final String MISSING= "00000000-0000-0000-0000-0000000000c9";
    private static final Instant DUE= Instant.parse("2026-12-09T10:10:00Z");
    private static final Charge STORED= new Charge(CHARGE, ACCOUNT, ChargeKind.TRIP, new BigDecimal("4.50"),
            ChargeStatus.PENDING, DUE);
    private static final OpenCharge OPEN= new OpenCharge(CHARGE, ChargeKind.TRIP, "t1", null, new BigDecimal("4.50"),
            ChargeStatus.PENDING, Instant.parse("2026-12-09T09:40:00Z"), DUE);
    private static final PaymentMethod METHOD= new PaymentMethod("pm1", ACCOUNT, PaymentMethodType.CARD, "sim_pm_1",
            "Visa •••• 4242", Instant.parse("2026-11-01T10:00:00Z"));

    private ChargeRepository charges;
    private PaymentAttemptRepository attempts;
    private PaymentMethodRepository methods;
    private RevenueShareRepository revenue;
    private PaymentGateway gateway;
    private ChargeService service;

    @BeforeEach
    void setUp() {
        charges= mock(ChargeRepository.class);
        attempts= mock(PaymentAttemptRepository.class);
        methods= mock(PaymentMethodRepository.class);
        revenue= mock(RevenueShareRepository.class);
        gateway= mock(PaymentGateway.class);
        var accounts= mock(AccountRepository.class);
        given(accounts.findByEmail(EMAIL)).willReturn(Optional.of(
                new Account(ACCOUNT, "Emma", EMAIL, "hash", Role.USER, null, AccountStatus.ACTIVE)));
        given(charges.lock(CHARGE)).willReturn(Optional.of(STORED));
        given(charges.open(ACCOUNT)).willReturn(List.of(OPEN));
        given(methods.active(ACCOUNT)).willReturn(Optional.of(METHOD));
        service= new ChargeService(charges, attempts, methods, revenue, gateway, accounts,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void openChargesAreTheOnesOfTheLoggedInUser() {
        // Testa: listar o que o utilizador ainda tem por pagar.
        // Como: o repositório devolve uma cobrança em aberto para a conta do email.
        // Espera: o serviço devolve essa cobrança.
        assertThat(service.open(EMAIL)).containsExactly(OPEN);
    }

    @Test
    void payingChargesTheCurrentMethodAndSettlesTheCharge() {
        // Testa: pagar à mão uma cobrança em aberto com o método atual.
        // Como: o gateway aceita a cobrança de 4.50 €.
        // Espera: tentativa SUCCEEDED com a referência do gateway, cobrança liquidada e devolvida como PAID.
        given(gateway.charge(eq("sim_pm_1"), eq(new BigDecimal("4.50")), anyString()))
                .willReturn(new GatewayCharge.Succeeded("sim_tx_1"));

        var paid= service.pay(EMAIL, CHARGE);

        var attempt= ArgumentCaptor.forClass(PaymentAttempt.class);
        verify(attempts).add(attempt.capture());
        assertThat(attempt.getValue().chargeId()).isEqualTo(CHARGE);
        assertThat(attempt.getValue().paymentMethodId()).isEqualTo("pm1");
        assertThat(attempt.getValue().gatewayReference()).isEqualTo("sim_tx_1");
        assertThat(attempt.getValue().status()).isEqualTo(PaymentAttemptStatus.SUCCEEDED);
        verify(charges).settle(CHARGE, NOW);
        verify(revenue).record(CHARGE, NOW);
        assertThat(paid.status()).isEqualTo(ChargeStatus.PAID);
        assertThat(paid.amount()).isEqualByComparingTo("4.50");
    }

    @Test
    void everyAttemptGetsAnIdempotencyKeyOfItsOwn() {
        // Testa: repetir o pagamento de uma cobrança já recusada, como a nota da US4.2 pede.
        // Como: duas tentativas seguidas, a primeira recusada e a segunda aceite.
        // Espera: chaves de idempotência diferentes e nenhuma igual ao id da cobrança (que é a da cobrança automática).
        given(gateway.charge(anyString(), any(), anyString()))
                .willReturn(new GatewayCharge.Refused("sim_tx_1", RefusalReason.CARD_DECLINED))
                .willReturn(new GatewayCharge.Succeeded("sim_tx_2"));

        assertThatThrownBy(() -> service.pay(EMAIL, CHARGE)).isInstanceOf(ChargeException.class);
        service.pay(EMAIL, CHARGE);

        var keys= ArgumentCaptor.forClass(String.class);
        verify(gateway, times(2)).charge(anyString(), any(), keys.capture());
        assertThat(keys.getAllValues()).doesNotHaveDuplicates().doesNotContain(CHARGE);
    }

    @Test
    void aRefusedPaymentKeepsTheChargeOpenAndRecordsTheAttempt() {
        // Testa: o fornecedor recusa a cobrança.
        // Como: o gateway responde Refused.
        // Espera: 422 com mensagem fixa, tentativa REFUSED guardada e a cobrança continua por pagar.
        given(gateway.charge(anyString(), any(), anyString()))
                .willReturn(new GatewayCharge.Refused("sim_tx_1", RefusalReason.CARD_DECLINED));

        assertThatThrownBy(() -> service.pay(EMAIL, CHARGE))
                .isInstanceOfSatisfying(ChargeException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
                    assertThat(e).hasMessage("The payment was refused. Try again or change the payment method.");
                });

        var attempt= ArgumentCaptor.forClass(PaymentAttempt.class);
        verify(attempts).add(attempt.capture());
        assertThat(attempt.getValue().status()).isEqualTo(PaymentAttemptStatus.REFUSED);
        verify(charges, never()).settle(anyString(), any());
        verify(revenue, never()).record(anyString(), any());
    }

    @Test
    void aPaymentWaitingForApprovalKeepsTheChargeOpen() {
        // Testa: o MB WAY espera a aprovação do utilizador.
        // Como: o gateway responde Pending.
        // Espera: 409 a pedir a aprovação, tentativa PENDING guardada e a cobrança continua por pagar.
        given(gateway.charge(anyString(), any(), anyString())).willReturn(new GatewayCharge.Pending("sim_tx_1"));

        assertThatThrownBy(() -> service.pay(EMAIL, CHARGE))
                .isInstanceOfSatisfying(ChargeException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e).hasMessage("The payment waits for your approval. Approve it and check again.");
                });

        var attempt= ArgumentCaptor.forClass(PaymentAttempt.class);
        verify(attempts).add(attempt.capture());
        assertThat(attempt.getValue().status()).isEqualTo(PaymentAttemptStatus.PENDING);
        verify(charges, never()).settle(anyString(), any());
        verify(revenue, never()).record(anyString(), any());
    }

    @Test
    void anUnpaidChargeCanStillBeSettled() {
        // Testa: BR8, a cobrança que passou o prazo (UNPAID) continua a poder ser paga para desbloquear o utilizador.
        // Como: a cobrança está UNPAID e o gateway aceita.
        // Espera: cobrança liquidada.
        given(charges.lock(CHARGE)).willReturn(Optional.of(
                new Charge(CHARGE, ACCOUNT, ChargeKind.TRIP, new BigDecimal("4.50"), ChargeStatus.UNPAID, DUE)));
        given(charges.open(ACCOUNT)).willReturn(List.of(
                new OpenCharge(CHARGE, ChargeKind.TRIP, "t1", null, new BigDecimal("4.50"), ChargeStatus.UNPAID,
                        OPEN.createdAt(), DUE)));
        given(gateway.charge(anyString(), any(), anyString())).willReturn(new GatewayCharge.Succeeded("sim_tx_1"));

        assertThat(service.pay(EMAIL, CHARGE).status()).isEqualTo(ChargeStatus.PAID);

        verify(charges).settle(CHARGE, NOW);
    }

    @Test
    void payingWithoutAPaymentMethodIsAConflictAndNothingIsCharged() {
        // Testa: pagar sem método de pagamento.
        // Como: o utilizador não tem método ativo.
        // Espera: 409 com a mensagem que o frontend usa para abrir o formulário, sem tocar no gateway.
        given(methods.active(ACCOUNT)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.pay(EMAIL, CHARGE))
                .isInstanceOfSatisfying(ChargeException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e).hasMessage("Add a payment method before paying.");
                });

        verify(gateway, never()).charge(anyString(), any(), anyString());
    }

    @Test
    void aChargeThatDoesNotExistIsNotFound() {
        // Testa: pagar uma cobrança que não existe.
        // Como: o repositório não encontra o id.
        // Espera: 404 e nenhuma cobrança no gateway.
        given(charges.lock(MISSING)).willReturn(Optional.empty());

        assertNotFound(MISSING);
    }

    @Test
    void aChargeOfAnotherAccountIsNotFound() {
        // Testa: pagar a cobrança de outra conta.
        // Como: a cobrança existe mas é de outra conta.
        // Espera: 404, como se não existisse, e nenhuma cobrança no gateway.
        given(charges.lock(OTHERS)).willReturn(Optional.of(
                new Charge(OTHERS, "a2", ChargeKind.TRIP, new BigDecimal("4.50"), ChargeStatus.PENDING, DUE)));

        assertNotFound(OTHERS);
    }

    @Test
    void aChargeAlreadyPaidIsNotFound() {
        // Testa: pagar duas vezes a mesma cobrança.
        // Como: a cobrança já está PAID.
        // Espera: 404 e nenhuma cobrança no gateway.
        given(charges.lock(PAID_ONE)).willReturn(Optional.of(
                new Charge(PAID_ONE, ACCOUNT, ChargeKind.TRIP, new BigDecimal("4.50"), ChargeStatus.PAID, DUE)));

        assertNotFound(PAID_ONE);
    }

    @Test
    void anIdThatIsNotAUuidIsNotFound() {
        // Testa: pagar com um id que nem sequer é um UUID.
        // Como: o id é texto livre vindo do URL.
        // Espera: 404 como para qualquer cobrança desconhecida, sem ir à base nem ao gateway.
        assertNotFound("not-a-uuid");

        verify(charges, never()).lock(anyString());
    }

    private void assertNotFound(String id) {
        assertThatThrownBy(() -> service.pay(EMAIL, id))
                .isInstanceOfSatisfying(ChargeException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e).hasMessage("There is no charge to pay with this id.");
                });
        verify(gateway, never()).charge(anyString(), any(), anyString());
    }
}
