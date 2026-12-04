package pt.ua.tqs.penedomove.zone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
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
import pt.ua.tqs.penedomove.organisation.Client;
import pt.ua.tqs.penedomove.organisation.ClientRepository;
import pt.ua.tqs.penedomove.organisation.ClientType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ZoneAdministrationServiceTest {

    private static final Instant NOW= Instant.parse("2026-12-01T10:00:00Z");
    private static final JsonNode AREA= JsonMapper.builder().build().readTree("""
            {"type":"Polygon","coordinates":[[[0,0],[1,0],[1,1],[0,1],[0,0]]]}""");

    private ZoneRepository zones;
    private ZoneAdministrationService service;

    @BeforeEach
    void setUp() {
        zones= mock(ZoneRepository.class);
        var clients= mock(ClientRepository.class);
        service= new ZoneAdministrationService(zones, clients, Clock.fixed(NOW, ZoneOffset.UTC));
        given(clients.findById("c1")).willReturn(Optional.of(new Client("c1", "Penedo", ClientType.MUNICIPALITY)));
        given(zones.validArea(AREA.toString())).willReturn(true);
    }

    @Test
    void validZoneOfAnExistingClientIsStored() {
        // Testa: que uma zona válida de um cliente existente é guardada e devolvida.
        // Como: repositórios simulados com o cliente c1, área válida e find a devolver a zona; chama create com "Centro".
        // Espera: create devolve a zona guardada e add recebe o cliente c1, o nome Centro e a área em texto.
        var stored= new Zone("z1", "c1", "Centro", AREA);
        given(zones.find(anyString())).willReturn(Optional.of(stored));

        assertThat(service.create(new NewZone("c1", "Centro", AREA))).isEqualTo(stored);

        verify(zones).add(anyString(), eq("c1"), eq("Centro"), eq(AREA.toString()));
    }

    @Test
    void zoneNeedsAnExistingClient() {
        // Testa: que uma zona não pode ser criada para um cliente inexistente.
        // Como: repositório de clientes simulado sem o cliente "gone"; tenta criar a zona para esse cliente.
        // Espera: lança InvalidZoneException com "Unknown client" e add nunca é chamado.
        assertThatThrownBy(() -> service.create(new NewZone("gone", "Centro", AREA)))
                .isInstanceOf(InvalidZoneException.class)
                .hasMessage("Unknown client");
        verify(zones, never()).add(any(), any(), any(), any());
    }

    @Test
    void zoneNeedsAValidPolygon() {
        // Testa: que uma área que a base de dados não reconhece como polígono válido é recusada.
        // Como: validArea simulado a false para a área; tenta criar uma zona do cliente c1.
        // Espera: lança InvalidZoneException com a mensagem sobre Polygon ou MultiPolygon válido.
        given(zones.validArea(AREA.toString())).willReturn(false);

        assertThatThrownBy(() -> service.create(new NewZone("c1", "Centro", AREA)))
                .isInstanceOf(InvalidZoneException.class)
                .hasMessage("The area must be a valid GeoJSON Polygon or MultiPolygon");
    }

    @Test
    void listsTheZonesOfAClient() {
        // Testa: que a listagem devolve as zonas do cliente pedido.
        // Como: repositório simulado com findAll de c1 a devolver uma zona; chama zones("c1").
        // Espera: a lista contém só essa zona.
        var zone= new Zone("z1", "c1", "Centro", AREA);
        given(zones.findAll("c1")).willReturn(List.of(zone));

        assertThat(service.zones("c1")).containsExactly(zone);
    }

    @Test
    void removingMarksTheZoneAndUnknownZonesAreNotFound() {
        // Testa: que remover uma zona a marca como removida na hora atual e que uma zona desconhecida dá erro.
        // Como: repositório simulado com a zona z1; remove z1 e depois "ghost".
        // Espera: markRemoved recebe z1 e o instante fixo, e remover "ghost" lança ZoneNotFoundException.
        given(zones.find("z1")).willReturn(Optional.of(new Zone("z1", "c1", "Centro", AREA)));

        service.remove("z1");

        verify(zones).markRemoved("z1", NOW);
        assertThatThrownBy(() -> service.remove("ghost")).isInstanceOf(ZoneNotFoundException.class);
    }
}
