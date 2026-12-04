package pt.ua.tqs.penedomove.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;

class HubAdministrationServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final String ADMIN= "rui@penedomove.pt";
    private static final Location CENTRE= new Location(40.6405, -8.6538);
    private static final HubTerms TERMS= new HubTerms("Centro", CENTRE, 4);
    private static final NewHub NEW= new NewHub("hub-02", "c1", "Centro", CENTRE, 4);
    private static final Hub HUB= new Hub("HUB-02", "c1", "Centro", CENTRE, 4, 2);

    private HubRepository hubs;
    private HubChangeRepository changes;
    private ClientRepository clients;
    private HubAdministrationService service;

    @BeforeEach
    void setUp() {
        hubs= mock(HubRepository.class);
        changes= mock(HubChangeRepository.class);
        clients= mock(ClientRepository.class);
        service= new HubAdministrationService(hubs, changes, clients, Clock.fixed(NOW, ZoneOffset.UTC));
        given(clients.findById("c1")).willReturn(Optional.of(new Client("c1", "Penedo", ClientType.MUNICIPALITY)));
        given(hubs.find("HUB-02")).willReturn(Optional.of(HUB));
        given(hubs.lock("HUB-02")).willReturn(Optional.of(HUB));
    }

    @Test
    void creatingStoresTheHubWithAnUppercaseCodeAndRecordsIt() {
        // Testa: que criar um hub guarda o código em maiúsculas e regista a alteração CREATED com o autor.
        // Como: repositórios e relógio simulados; cria o hub "hub-02" do cliente c1 com o administrador de teste.
        // Espera: devolve o hub HUB-02, add é chamado com HUB-02 e os termos, e segue um HubChange CREATED.
        assertThat(service.create(ADMIN, NEW)).isEqualTo(HUB);

        verify(hubs).add("HUB-02", "c1", TERMS);
        verify(changes).add(new HubChange("HUB-02", HubChangeAction.CREATED, null, TERMS, ADMIN, NOW));
    }

    @Test
    void takenCodeIsRefusedEvenWhenTheOldHubWasRemoved() {
        // Testa: que um código já usado, mesmo por um hub removido, é recusado antes de gravar.
        // Como: repositório simulado com codeTaken a true para HUB-02; tenta criar o hub "hub-02".
        // Espera: lança HubCodeTakenException e add nunca é chamado.
        given(hubs.codeTaken("HUB-02")).willReturn(true);

        assertThatThrownBy(() -> service.create(ADMIN, NEW)).isInstanceOf(HubCodeTakenException.class);
        verify(hubs, never()).add(any(), any(), any());
    }

    @Test
    void concurrentDuplicateCodeIsAlsoRefused() {
        // Testa: que uma colisão de código detetada só pela base de dados também vira conflito.
        // Como: repositório simulado que lança DuplicateKeyException em add; tenta criar o hub "hub-02".
        // Espera: lança HubCodeTakenException.
        willThrow(new DuplicateKeyException("hub_code_key")).given(hubs).add(any(), any(), any());

        assertThatThrownBy(() -> service.create(ADMIN, NEW)).isInstanceOf(HubCodeTakenException.class);
    }

    @Test
    void hubNeedsAnExistingClient() {
        // Testa: que um hub não pode ser criado para um cliente inexistente.
        // Como: repositório de clientes simulado sem o cliente "gone"; tenta criar o hub HUB-03 para esse cliente.
        // Espera: lança InvalidHubException com a mensagem "Unknown client".
        var orphan= new NewHub("HUB-03", "gone", "Centro", CENTRE, 4);

        assertThatThrownBy(() -> service.create(ADMIN, orphan))
                .isInstanceOf(InvalidHubException.class)
                .hasMessage("Unknown client");
    }

    @Test
    void listsAndShowsActiveHubs() {
        // Testa: que a listagem e a consulta devolvem hubs ativos e que um código desconhecido dá erro.
        // Como: repositório simulado com findAll de c1 a devolver HUB; chama hubs, hub("hub-02") e hub("HUB-404").
        // Espera: a lista contém só HUB, hub("hub-02") devolve HUB e hub("HUB-404") lança HubNotFoundException.
        given(hubs.findAll("c1")).willReturn(List.of(HUB));

        assertThat(service.hubs("c1")).containsExactly(HUB);
        assertThat(service.hub("hub-02")).isEqualTo(HUB);
        assertThatThrownBy(() -> service.hub("HUB-404")).isInstanceOf(HubNotFoundException.class);
    }

    @Test
    void updatingChangesTheTermsAndRecordsBeforeAndAfter() {
        // Testa: que atualizar um hub grava os novos termos e regista a alteração com os valores antes e depois.
        // Como: repositório simulado que devolve o hub já atualizado; atualiza hub-02 para "Centro Norte" e capacidade 6.
        // Espera: devolve o hub atualizado; update recebe HUB-02 e os novos termos; add regista UPDATED com antes e depois.
        var enlarged= new HubTerms("Centro Norte", CENTRE, 6);
        var after= new Hub("HUB-02", "c1", "Centro Norte", CENTRE, 6, 2);
        given(hubs.find("HUB-02")).willReturn(Optional.of(after));

        assertThat(service.update(ADMIN, "hub-02", enlarged)).isEqualTo(after);

        verify(hubs).update("HUB-02", enlarged);
        verify(changes).add(new HubChange("HUB-02", HubChangeAction.UPDATED, TERMS, enlarged, ADMIN, NOW));
    }

    @Test
    void capacityCannotDropBelowTheVehiclesAtTheHub() {
        // Testa: que a capacidade de um hub não pode ficar abaixo do número de veículos que lá estão.
        // Como: hub HUB-02 simulado com 2 veículos; tenta atualizar a capacidade para 1.
        // Espera: lança CapacityBelowVehiclesException e update do repositório nunca é chamado.
        assertThatThrownBy(() -> service.update(ADMIN, "HUB-02", new HubTerms("Centro", CENTRE, 1)))
                .isInstanceOf(CapacityBelowVehiclesException.class);
        verify(hubs, never()).update(any(), any());
    }

    @Test
    void capacityEqualToTheVehiclesIsAllowed() {
        // Testa: que uma capacidade igual ao número de veículos do hub é aceite.
        // Como: hub HUB-02 simulado com 2 veículos; atualiza a capacidade para 2.
        // Espera: update é chamado com HUB-02 e os termos de capacidade 2, sem exceção.
        service.update(ADMIN, "HUB-02", new HubTerms("Centro", CENTRE, 2));

        verify(hubs).update("HUB-02", new HubTerms("Centro", CENTRE, 2));
    }

    @Test
    void updatingAnUnknownOrRemovedHubIsNotFound() {
        // Testa: que atualizar um hub inexistente ou removido devolve erro de não encontrado.
        // Como: repositório simulado sem o hub HUB-404; tenta atualizá-lo com os termos TERMS.
        // Espera: lança HubNotFoundException.
        assertThatThrownBy(() -> service.update(ADMIN, "HUB-404", TERMS)).isInstanceOf(HubNotFoundException.class);
    }

    @Test
    void removingMarksTheHubAndRecordsIt() {
        // Testa: que remover um hub o marca como removido na data atual e regista a alteração REMOVED.
        // Como: hub HUB-02 simulado sem veículos em uso; chama remove com "hub-02" e o administrador de teste.
        // Espera: markRemoved recebe HUB-02 e o instante fixo, e add regista REMOVED com os termos anteriores.
        service.remove(ADMIN, "hub-02");

        verify(hubs).markRemoved("HUB-02", NOW);
        verify(changes).add(new HubChange("HUB-02", HubChangeAction.REMOVED, TERMS, null, ADMIN, NOW));
    }

    @Test
    void hubInUseCannotBeRemoved() {
        // Testa: que um hub em uso não pode ser removido.
        // Como: repositório simulado com inUse a true para HUB-02; tenta remover o hub.
        // Espera: lança HubInUseException e markRemoved nunca é chamado.
        given(hubs.inUse("HUB-02")).willReturn(true);

        assertThatThrownBy(() -> service.remove(ADMIN, "HUB-02")).isInstanceOf(HubInUseException.class);
        verify(hubs, never()).markRemoved(any(), any());
    }

    @Test
    void removingAnUnknownHubIsNotFound() {
        // Testa: que remover um hub inexistente devolve erro de não encontrado.
        // Como: repositório simulado sem o hub HUB-404; tenta remover esse código.
        // Espera: lança HubNotFoundException.
        assertThatThrownBy(() -> service.remove(ADMIN, "HUB-404")).isInstanceOf(HubNotFoundException.class);
    }

    @Test
    void historyCanBeFilteredByHubWhateverTheCase() {
        // Testa: que o histórico filtra pelo código do hub sem distinguir maiúsculas e sem filtro devolve vazio.
        // Como: histórico simulado com um HubChange CREATED de HUB-02; consulta com "hub-02" e com null.
        // Espera: com "hub-02" devolve só essa alteração e com null a lista vem vazia.
        var change= new HubChange("HUB-02", HubChangeAction.CREATED, null, TERMS, ADMIN, NOW);
        given(changes.list("HUB-02")).willReturn(List.of(change));

        assertThat(service.changes("hub-02")).containsExactly(change);
        assertThat(service.changes(null)).isEmpty();
    }
}
