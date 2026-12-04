package pt.ua.tqs.penedomove.organisation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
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
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

class ClientAdministrationServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final String ADMIN= "rui@penedomove.pt";
    private static final ClientTerms TERMS= new ClientTerms(
            "Junta de Cacia", ClientType.PARISH_COUNCIL, new BigDecimal("95"), new BigDecimal("90"), new BigDecimal("10"));
    private static final ClientTerms NEW_TERMS= new ClientTerms(
            "Junta de Cacia", ClientType.PARISH_COUNCIL, new BigDecimal("97"), new BigDecimal("90"), new BigDecimal("12"));
    private static final ClientDetails EXISTING= ClientDetails.of("c1", TERMS);

    private ClientRepository clients;
    private ClientChangeRepository changes;
    private ApplicationEventPublisher events;
    private ClientAdministrationService service;

    @BeforeEach
    void setUp() {
        clients= mock(ClientRepository.class);
        changes= mock(ClientChangeRepository.class);
        events= mock(ApplicationEventPublisher.class);
        service= new ClientAdministrationService(clients, changes, events, Clock.fixed(NOW, ZoneOffset.UTC));
        given(clients.findDetails("c1")).willReturn(Optional.of(EXISTING));
        given(clients.findDetails("ghost")).willReturn(Optional.empty());
    }

    @Test
    void registeringStoresTheClientAndRecordsItsCreation() {
        // Testa: que registar um cliente grava-o e regista a criação no histórico.
        // Como: serviço com repositórios mock e relógio fixo em 10:00 UTC; regista TERMS com o admin.
        // Espera: register recebe o cliente com id gerado e CREATED é gravado com autor e hora.
        var created= service.register(ADMIN, TERMS);

        assertThat(created.terms()).isEqualTo(TERMS);
        assertThat(created.id()).isNotBlank();
        verify(clients).register(created);
        verify(changes).add(new ClientChange(created.id(), ClientChangeAction.CREATED, null, TERMS, ADMIN, NOW));
    }

    @Test
    void registeringATakenNameIsRefused() {
        // Testa: que um nome já usado impede o registo e qualquer escrita.
        // Como: nameTaken devolve true para "Junta de Cacia" e depois chama register.
        // Espera: ClientNameTakenException, sem escrita em clientes nem no histórico.
        given(clients.nameTaken("Junta de Cacia", null)).willReturn(true);

        assertThatThrownBy(() -> service.register(ADMIN, TERMS)).isInstanceOf(ClientNameTakenException.class);
        verify(clients, never()).register(any());
        verify(changes, never()).add(any());
    }

    @Test
    void nameTakenByAConcurrentRegistrationIsAlsoRefused() {
        // Testa: que uma colisão de nome na BD durante o registo é tratada como nome já usado.
        // Como: register lança DataIntegrityViolationException com o índice client_name_active_idx.
        // Espera: ClientNameTakenException.
        willThrow(new DataIntegrityViolationException("client_name_active_idx")).given(clients).register(any());

        assertThatThrownBy(() -> service.register(ADMIN, TERMS)).isInstanceOf(ClientNameTakenException.class);
    }

    @Test
    void listsAndShowsActiveClients() {
        // Testa: que o serviço lista os clientes ativos e mostra um por id, falhando se não existir.
        // Como: mock de findAllDetails com o cliente c1; depois consulta c1 e ghost.
        // Espera: lista com EXISTING, detalhe de c1 e ClientNotFoundException para ghost.
        given(clients.findAllDetails()).willReturn(List.of(EXISTING));

        assertThat(service.clients()).containsExactly(EXISTING);
        assertThat(service.client("c1")).isEqualTo(EXISTING);
        assertThatThrownBy(() -> service.client("ghost")).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void updatingReplacesTheTermsAndRecordsBeforeAndAfter() {
        // Testa: que atualizar um cliente substitui os termos e regista os termos antes e depois.
        // Como: atualiza c1 com NEW_TERMS (comissão 12) e verifica o replace e o histórico UPDATED.
        // Espera: detalhe igual a ClientDetails com os novos termos, e UPDATED com antes e depois.
        var updated= service.update(ADMIN, "c1", NEW_TERMS);

        assertThat(updated).isEqualTo(ClientDetails.of("c1", NEW_TERMS));
        verify(clients).replace(updated);
        verify(changes).add(new ClientChange("c1", ClientChangeAction.UPDATED, TERMS, NEW_TERMS, ADMIN, NOW));
    }

    @Test
    void updatingMayKeepTheSameNameButNotTakeAnotherClients() {
        // Testa: que atualizar não aceita um nome que outro cliente já usa.
        // Como: nameTaken devolve true para "Junta de Eixo" excluindo c1, e chama update com esse nome.
        // Espera: ClientNameTakenException e nenhum replace.
        given(clients.nameTaken("Junta de Eixo", "c1")).willReturn(true);
        var renamed= new ClientTerms("Junta de Eixo", ClientType.PARISH_COUNCIL, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE);

        assertThatThrownBy(() -> service.update(ADMIN, "c1", renamed)).isInstanceOf(ClientNameTakenException.class);
        verify(clients, never()).replace(any());
    }

    @Test
    void updatingAnUnknownOrRemovedClientIsNotFound() {
        // Testa: que atualizar um cliente inexistente ou removido falha.
        // Como: chama update com o id "ghost", que findDetails devolve vazio, com os termos NEW_TERMS.
        // Espera: ClientNotFoundException.
        assertThatThrownBy(() -> service.update(ADMIN, "ghost", NEW_TERMS)).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void removingMarksTheClientRecordsItAndAnnouncesIt() {
        // Testa: que remover marca o cliente como removido, regista o histórico e publica ClientRemoved.
        // Como: remove c1 com o admin, usando repositórios e publicador de eventos mock e relógio em 10:00 UTC.
        // Espera: markRemoved com c1 e a hora 10:00, REMOVED com os termos antigos e o evento ClientRemoved.
        service.remove(ADMIN, "c1");

        verify(clients).markRemoved("c1", NOW);
        verify(changes).add(new ClientChange("c1", ClientChangeAction.REMOVED, TERMS, null, ADMIN, NOW));
        verify(events).publishEvent(new ClientRemoved("c1"));
    }

    @Test
    void clientInUseCannotBeRemoved() {
        // Testa: que um cliente com hubs, veículos ou reservas não pode ser removido.
        // Como: mock de inUse a devolver true para c1; chama remove com o admin.
        // Espera: ClientInUseException, sem markRemoved nem evento publicado.
        given(clients.inUse("c1")).willReturn(true);

        assertThatThrownBy(() -> service.remove(ADMIN, "c1")).isInstanceOf(ClientInUseException.class);
        verify(clients, never()).markRemoved(any(), any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void removingAnUnknownOrRemovedClientIsNotFound() {
        // Testa: que remover um cliente inexistente ou já removido falha.
        // Como: chama remove com o id "ghost", que findDetails devolve vazio.
        // Espera: ClientNotFoundException.
        assertThatThrownBy(() -> service.remove(ADMIN, "ghost")).isInstanceOf(ClientNotFoundException.class);
    }

    @Test
    void historyCanBeFilteredByClient() {
        // Testa: que o histórico pode ser filtrado por cliente.
        // Como: mock de list("c1") com uma alteração CREATED; chama changes("c1").
        // Espera: lista com só essa alteração.
        var change= new ClientChange("c1", ClientChangeAction.CREATED, null, TERMS, ADMIN, NOW);
        given(changes.list("c1")).willReturn(List.of(change));

        assertThat(service.changes("c1")).containsExactly(change);
    }

    @Test
    void percentagesAreKeptWithTwoDecimals() {
        // Testa: que a comissão guardada tem sempre duas casas decimais.
        // Como: regista com comissão 10 (sem casas) e captura o ClientDetails enviado a register.
        // Espera: comissão igual a 10 em valor e 10.00 como texto.
        var captor= ArgumentCaptor.forClass(ClientDetails.class);

        service.register(ADMIN, TERMS);

        verify(clients).register(captor.capture());
        assertThat(captor.getValue().commissionPct()).isEqualByComparingTo("10").hasToString("10.00");
    }
}
