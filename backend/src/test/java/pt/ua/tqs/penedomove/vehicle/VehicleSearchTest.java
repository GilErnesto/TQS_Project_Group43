package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.hub.Location;

class VehicleSearchTest {

    @Test
    void withoutLocationTheSearchIsNotSortedByDistance() {
        // Testa: que uma pesquisa sem coordenadas não é ordenada por distância e não tem origem.
        // Como: chama VehicleSearch.of com todos os argumentos a null, sem hub, tipo nem localização.
        // Espera: origin() é null e sortedByDistance() é false.
        var search= VehicleSearch.of(null, null, null, null);

        assertThat(search.origin()).isNull();
        assertThat(search.sortedByDistance()).isFalse();
    }

    @Test
    void withLatAndLonTheSearchIsSortedByDistance() {
        // Testa: que uma pesquisa com latitude e longitude fica ordenada por distância a partir desse ponto.
        // Como: chama VehicleSearch.of com HUB-01, E_BIKE, lat 40.64 e lon -8.65, sem base de dados.
        // Espera: origin() é igual a Location(40.64, -8.65) e sortedByDistance() é true.
        var search= VehicleSearch.of("HUB-01", VehicleType.E_BIKE, 40.64, -8.65);

        assertThat(search.origin()).isEqualTo(new Location(40.64, -8.65));
        assertThat(search.sortedByDistance()).isTrue();
    }

    @Test
    void halfALocationIsRefused() {
        // Testa: que uma localização incompleta, só com latitude ou só com longitude, é recusada.
        // Como: chama VehicleSearch.of só com lat 40.64 e depois só com lon -8.65, sem outros filtros.
        // Espera: as duas chamadas lançam InvalidSearchException.
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 40.64, null)).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> VehicleSearch.of(null, null, null, -8.65)).isInstanceOf(InvalidSearchException.class);
    }

    @Test
    void locationOutOfRangeIsRefused() {
        // Testa: que coordenadas fora dos intervalos válidos de latitude e longitude são recusadas.
        // Como: chama VehicleSearch.of com lat 91.0 e lon 0.0, e depois com lat 0.0 e lon -181.0.
        // Espera: as duas chamadas lançam InvalidSearchException.
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 91.0, 0.0)).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 0.0, -181.0)).isInstanceOf(InvalidSearchException.class);
    }

    @Test
    void locationThatIsNotANumberIsRefused() {
        // Testa: que coordenadas NaN, na latitude ou na longitude, são recusadas.
        // Como: VehicleSearch.of com Double.NaN como lat e lon 0.0, depois lat 0.0 com Double.NaN como lon.
        // Espera: as duas chamadas lançam InvalidSearchException.
        assertThatThrownBy(() -> VehicleSearch.of(null, null, Double.NaN, 0.0))
                .isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 0.0, Double.NaN))
                .isInstanceOf(InvalidSearchException.class);
    }

    @Test
    void blankHubCodeMeansAnyHub() {
        // Testa: que um código de hub só com espaços significa qualquer hub, e os espaços são removidos.
        // Como: chama VehicleSearch.of com o hubCode "  " e depois com " HUB-01 ", sem outros filtros.
        // Espera: hubCode() é null no primeiro caso e "HUB-01" no segundo.
        assertThat(VehicleSearch.of("  ", null, null, null).hubCode()).isNull();
        assertThat(VehicleSearch.of(" HUB-01 ", null, null, null).hubCode()).isEqualTo("HUB-01");
    }
}
