package pt.ua.tqs.penedomove.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import pt.ua.tqs.penedomove.account.Account;
import pt.ua.tqs.penedomove.account.AccountRepository;
import pt.ua.tqs.penedomove.account.AccountStatus;
import pt.ua.tqs.penedomove.account.Role;
import pt.ua.tqs.penedomove.vehicle.UserProfile;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

class ClientRulesServiceTest {

    private static final String MANAGER= "manager@example.com";
    private static final Account ACCOUNT= new Account("m1", "Manager", MANAGER, "hash", Role.CLIENT_MANAGER, "c1",
            AccountStatus.ACTIVE);
    private static final Instant NOW= Instant.parse("2026-12-08T10:00:00Z");
    private static final ClientRules.Rate BIKE_TOURIST= new ClientRules.Rate(VehicleType.E_BIKE, UserProfile.TOURIST,
            new BigDecimal("0.20"));

    private RuleSetRepository ruleSets;
    private AccountRepository accounts;
    private ClientRulesService service;

    @BeforeEach
    void setUp() {
        ruleSets= mock(RuleSetRepository.class);
        accounts= mock(AccountRepository.class);
        given(accounts.findByEmail(MANAGER)).willReturn(Optional.of(ACCOUNT));
        service= new ClientRulesService(ruleSets, accounts, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static ClientRulesRequest request(ClientRules.Rate... rates) {
        return new ClientRulesRequest(90, new BigDecimal("0.50"), new BigDecimal("3.00"), Arrays.asList(rates));
    }

    private void refused(ClientRulesRequest request, String message) {
        assertThatThrownBy(() -> service.replace(MANAGER, request))
                .isInstanceOf(InvalidRulesException.class)
                .hasMessage(message);
        verify(ruleSets, never()).add(any(), any(), any());
        verify(ruleSets, never()).close(any(), any());
    }

    @Test
    void theManagerSeesTheirClientsCurrentRules() {
        // Testa: GET das regras atuais do cliente do gestor.
        // Como: o gestor pertence ao cliente c1, que tem regras.
        // Espera: as regras de c1.
        var current= new ClientRules(NOW, 120, new BigDecimal("0.40"), new BigDecimal("4.00"), List.of(BIKE_TOURIST));
        given(ruleSets.current("c1")).willReturn(Optional.of(current));

        assertThat(service.rules(MANAGER)).isEqualTo(current);
    }

    @Test
    void aClientWithoutRulesIsNotFound() {
        // Testa: um cliente ainda sem regras.
        // Como: não há rule set atual.
        // Espera: 404.
        assertThatThrownBy(() -> service.rules(MANAGER)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void newRulesCloseTheCurrentOnesAndStartNow() {
        // Testa: AC da US8.6, mudar as regras cria uma nova versão, válida a partir de agora.
        // Como: o cliente tem o rule set r1; o gestor envia 90 min, 0.50 €/min extra, 3.00 € de no-show e um preço.
        // Espera: r1 fechado agora, antes de a nova versão ser criada pelo gestor m1 com esses valores.
        given(ruleSets.lockCurrent("c1")).willReturn(Optional.of("r1"));
        var saved= new ClientRules(NOW, 90, new BigDecimal("0.50"), new BigDecimal("3.00"), List.of(BIKE_TOURIST));
        given(ruleSets.current("c1")).willReturn(Optional.of(saved));

        var result= service.replace(MANAGER, request(BIKE_TOURIST));

        assertThat(result).isEqualTo(saved);
        var order= inOrder(ruleSets);
        order.verify(ruleSets).close("r1", NOW);
        var added= ArgumentCaptor.forClass(ClientRules.class);
        order.verify(ruleSets).add(eq("c1"), added.capture(),
                eq("m1"));
        assertThat(added.getValue()).isEqualTo(saved);
    }

    @Test
    void theFirstRulesOfAClientCloseNothing() {
        // Testa: um cliente sem regras recebe as primeiras.
        // Como: não há rule set atual para fechar.
        // Espera: só a nova versão é criada.
        given(ruleSets.current("c1")).willReturn(Optional.of(
                new ClientRules(NOW, 90, new BigDecimal("0.50"), new BigDecimal("3.00"), List.of(BIKE_TOURIST))));

        service.replace(MANAGER, request(BIKE_TOURIST));

        verify(ruleSets, never()).close(any(), any());
        verify(ruleSets).add(eq("c1"), any(), eq("m1"));
    }

    @Test
    void theMaximumDurationMustBeFromOneMinuteToADay() {
        // Testa: a duração máxima é validada.
        // Como: 0, 1441 e sem valor.
        // Espera: 400 com a mensagem; nada muda.
        var message= "The maximum duration must be between 1 and 1440 minutes.";
        refused(new ClientRulesRequest(0, BigDecimal.ONE, BigDecimal.ONE, List.of(BIKE_TOURIST)), message);
        refused(new ClientRulesRequest(1441, BigDecimal.ONE, BigDecimal.ONE, List.of(BIKE_TOURIST)), message);
        refused(new ClientRulesRequest(null, BigDecimal.ONE, BigDecimal.ONE, List.of(BIKE_TOURIST)), message);
    }

    @Test
    void amountsMustBeEurosWithAtMostTwoDecimalPlaces() {
        // Testa: os valores em euros são validados.
        // Como: taxa extra negativa, no-show com 3 casas decimais, preço em falta, no-show de um milhão.
        // Espera: 400 com a mensagem de cada um.
        refused(new ClientRulesRequest(90, new BigDecimal("-0.10"), BigDecimal.ONE, List.of(BIKE_TOURIST)),
                "The overtime rate per minute must be an amount of euros from 0 up to 2 decimal places.");
        refused(new ClientRulesRequest(90, BigDecimal.ONE, new BigDecimal("1.005"), List.of(BIKE_TOURIST)),
                "The no-show fee must be an amount of euros from 0 up to 2 decimal places.");
        refused(new ClientRulesRequest(90, BigDecimal.ONE, new BigDecimal("1000000"), List.of(BIKE_TOURIST)),
                "The no-show fee must be an amount of euros from 0 up to 2 decimal places.");
        refused(request(new ClientRules.Rate(VehicleType.E_SCOOTER, UserProfile.RESIDENT, null)),
                "The price per minute of E_SCOOTER for RESIDENT must be an amount of euros from 0 up to 2 decimal places.");
    }

    @Test
    void theRatesMustLetSomeoneUseAVehicleOncePerTypeAndProfile() {
        // Testa: a lista de preços é validada.
        // Como: sem preços, um preço sem tipo e dois preços para E_BIKE/TOURIST.
        // Espera: 400 com a mensagem de cada um.
        refused(request(), "Let at least one user profile use one vehicle type.");
        refused(new ClientRulesRequest(90, BigDecimal.ONE, BigDecimal.ONE, null),
                "Let at least one user profile use one vehicle type.");
        refused(request(new ClientRules.Rate(null, UserProfile.TOURIST, BigDecimal.ONE)),
                "Each rate needs a vehicle type and a user profile.");
        var withNull= new ArrayList<ClientRules.Rate>();
        withNull.add(null);
        refused(new ClientRulesRequest(90, BigDecimal.ONE, BigDecimal.ONE, withNull),
                "Each rate needs a vehicle type and a user profile.");
        refused(request(BIKE_TOURIST, new ClientRules.Rate(VehicleType.E_BIKE, UserProfile.TOURIST, BigDecimal.ONE)),
                "E_BIKE for TOURIST has more than one rate.");
        refused(null, "The rules are required.");
    }

    @Test
    void anAccountWithoutAClientCannotChangeRules() {
        // Testa: só um gestor com organização muda as regras.
        // Como: a conta não tem client_id.
        // Espera: AccessDeniedException (403); nada muda.
        given(accounts.findByEmail("nobody@example.com")).willReturn(Optional.of(
                new Account("x", "X", "nobody@example.com", "hash", Role.CLIENT_MANAGER, null, AccountStatus.ACTIVE)));

        assertThatThrownBy(() -> service.replace("nobody@example.com", request(BIKE_TOURIST)))
                .isInstanceOf(AccessDeniedException.class);
        verify(ruleSets, never()).add(any(), any(), any());
    }
}
