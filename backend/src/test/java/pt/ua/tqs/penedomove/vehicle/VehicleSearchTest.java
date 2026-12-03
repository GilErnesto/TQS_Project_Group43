package pt.ua.tqs.penedomove.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import pt.ua.tqs.penedomove.hub.Location;

class VehicleSearchTest {

    @Test
    void withoutLocationTheSearchIsNotSortedByDistance() {
        var search= VehicleSearch.of(null, null, null, null);

        assertThat(search.origin()).isNull();
        assertThat(search.sortedByDistance()).isFalse();
    }

    @Test
    void withLatAndLonTheSearchIsSortedByDistance() {
        var search= VehicleSearch.of("HUB-01", VehicleType.E_BIKE, 40.64, -8.65);

        assertThat(search.origin()).isEqualTo(new Location(40.64, -8.65));
        assertThat(search.sortedByDistance()).isTrue();
    }

    @Test
    void halfALocationIsRefused() {
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 40.64, null)).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> VehicleSearch.of(null, null, null, -8.65)).isInstanceOf(InvalidSearchException.class);
    }

    @Test
    void locationOutOfRangeIsRefused() {
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 91.0, 0.0)).isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 0.0, -181.0)).isInstanceOf(InvalidSearchException.class);
    }

    @Test
    void locationThatIsNotANumberIsRefused() {
        assertThatThrownBy(() -> VehicleSearch.of(null, null, Double.NaN, 0.0))
                .isInstanceOf(InvalidSearchException.class);
        assertThatThrownBy(() -> VehicleSearch.of(null, null, 0.0, Double.NaN))
                .isInstanceOf(InvalidSearchException.class);
    }

    @Test
    void blankHubCodeMeansAnyHub() {
        assertThat(VehicleSearch.of("  ", null, null, null).hubCode()).isNull();
        assertThat(VehicleSearch.of(" HUB-01 ", null, null, null).hubCode()).isEqualTo("HUB-01");
    }
}
