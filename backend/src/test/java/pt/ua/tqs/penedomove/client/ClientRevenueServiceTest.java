package pt.ua.tqs.penedomove.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.payment.ChargeKind;
import pt.ua.tqs.penedomove.payment.ChargeStatus;

class ClientRevenueServiceTest {

    private static final String MANAGER= "manager@example.com";
    private static final ClientRevenue.Paid PAID= new ClientRevenue.Paid(new BigDecimal("10.00"), 3,
            new BigDecimal("30.00"), new BigDecimal("3.00"), new BigDecimal("27.00"));

    private RevenueRepository revenue;
    private AccountRepository accounts;

    @BeforeEach
    void setUp() {
        revenue= mock(RevenueRepository.class);
        accounts= mock(AccountRepository.class);
        manager("c1");
        given(revenue.paid(any(), any(), any())).willReturn(Optional.of(PAID));
    }

    private void manager(String clientId) {
        given(accounts.findByEmail(MANAGER)).willReturn(Optional.of(
                new Account("m1", "Carlos", MANAGER, "hash", Role.CLIENT_MANAGER, clientId, AccountStatus.ACTIVE)));
    }

    private ClientRevenueService at(String now) {
        return new ClientRevenueService(revenue, accounts, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }

    private static ClientRevenue.UnpaidCharge unpaid(String id, String amount) {
        return new ClientRevenue.UnpaidCharge(id, ChargeKind.TRIP, "EB-001", Instant.parse("2026-12-03T10:00:00Z"),
                new BigDecimal(amount), ChargeStatus.UNPAID);
    }

    @Test
    void theMonthShowsWhatWasPaidAndAddsUpWhatWasNot() {
        // Testa: US8.7, o mês junta o que foi pago (total, comissão, líquido) e soma à parte o que falta pagar.
        // Como: 30 € pagos com 3 € de comissão; duas cobranças por pagar, de 4.50 e 2.25.
        // Espera: os valores pagos tal como gravados e 6.75 por pagar, sem entrar no total.
        var debts= List.of(unpaid("x1", "4.50"), unpaid("x2", "2.25"));
        given(revenue.unpaid(any(), any(), any())).willReturn(debts);

        assertThat(at("2026-12-11T10:00:00Z").monthOf(MANAGER, "2026-12")).isEqualTo(new ClientRevenue("2026-12",
                new BigDecimal("10.00"), 3, new BigDecimal("30.00"), new BigDecimal("3.00"), new BigDecimal("27.00"),
                new BigDecimal("6.75"), debts));
    }

    @Test
    void theMonthIsCountedInLisbonTime() {
        // Testa: os limites do mês são à meia-noite de Lisboa, incluindo a hora de verão.
        // Como: julho de 2026, em que Lisboa está uma hora à frente de UTC.
        // Espera: o repositório recebe c1 e de 30 de junho às 23:00Z a 31 de julho às 23:00Z.
        at("2026-12-11T10:00:00Z").monthOf(MANAGER, "2026-07");

        var start= Instant.parse("2026-06-30T23:00:00Z");
        var end= Instant.parse("2026-07-31T23:00:00Z");
        verify(revenue).paid("c1", start, end);
        verify(revenue).unpaid("c1", start, end);
    }

    @ParameterizedTest
    @ValueSource(strings= {"", "   "})
    void withoutAMonthItIsTheCurrentOneInLisbon(String month) {
        // Testa: sem mês, mostra o mês atual em Lisboa.
        // Como: 31 de julho às 23:30Z, que em Lisboa já é 1 de agosto; mês vazio, em branco e null.
        // Espera: 2026-08.
        var service= at("2026-07-31T23:30:00Z");

        assertThat(service.monthOf(MANAGER, month).month()).isEqualTo("2026-08");
        assertThat(service.monthOf(MANAGER, null).month()).isEqualTo("2026-08");
    }

    @ParameterizedTest
    @ValueSource(strings= {"2026-13", "2026-00", "12-2026", "december", "2026-12-01", "+999999999-12"})
    void aMonthThatIsNotOneIsRefused(String month) {
        // Testa: um mês mal escrito ou que não existe é recusado.
        // Como: vários textos que não são yyyy-MM.
        // Espera: InvalidMonthException e o repositório não é consultado.
        var service= at("2026-12-11T10:00:00Z");

        assertThatThrownBy(() -> service.monthOf(MANAGER, month))
                .isInstanceOf(InvalidMonthException.class)
                .hasMessage("The month must be written as YYYY-MM.");
        verifyNoInteractions(revenue);
    }

    @Test
    void anAccountWithoutOrganisationIsRefused() {
        // Testa: quem não tem organização não vê receitas.
        // Como: a conta existe mas sem clientId.
        // Espera: AccessDeniedException.
        manager(null);
        var service= at("2026-12-11T10:00:00Z");

        assertThatThrownBy(() -> service.monthOf(MANAGER, "2026-12")).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(revenue);
    }

    @Test
    void aRemovedOrganisationIsNotFound() {
        // Testa: a organização da conta já não existe.
        // Como: o repositório não encontra o cliente.
        // Espera: ResourceNotFoundException.
        given(revenue.paid(any(), any(), any())).willReturn(Optional.empty());
        var service= at("2026-12-11T10:00:00Z");

        assertThatThrownBy(() -> service.monthOf(MANAGER, "2026-12")).isInstanceOf(ResourceNotFoundException.class);
    }
}
