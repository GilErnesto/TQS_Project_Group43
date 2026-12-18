package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.in;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.pavelicii.allpairs4j.Case;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest
@AutoConfigureMockMvc
class BookingPairwiseIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    static Stream<Case> pairwiseCases() {
        return BookingPairwiseCases.pairwise().stream();
    }

    @ParameterizedTest(name= "{index}: {0}")
    @MethodSource("pairwiseCases")
    void bookingFollowsTheRulesForEveryPairOfConditions(Case testCase) throws Exception {
        // Testa: T7, a reserva (US8.1) com as condições de BR1, BR6, BR7, BR8, BR9 e do meio de pagamento combinadas.
        // Como: um caso por linha do conjunto pairwise; monta os dados, reserva e compara com o oráculo das regras.
        // Espera: 201 e veículo RESERVED só quando nenhuma condição falha; senão 4xx com uma das mensagens das falhas
        // presentes, sem reserva nova e com o veículo no mesmo estado.
        var scenario= new Scenario(testCase);

        var result= scenario.book();

        if (BookingPairwiseCases.isValid(testCase)) {
            result.andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ACTIVE"));
            assertThat(scenario.vehicleState()).isEqualTo("RESERVED");
            assertThat(scenario.bookingsOfVehicle()).isEqualTo(1);
        } else {
            result.andExpect(status().is4xxClientError())
                    .andExpect(jsonPath("$.message").value(in(BookingPairwiseCases.faults(testCase))));
            assertThat(scenario.vehicleState()).isEqualTo(testCase.get(BookingPairwiseCases.VEHICLE_STATE));
            assertThat(scenario.bookingsOfVehicle()).isZero();
        }
    }

    @Test
    void aBookingWithEveryConditionMetIsCreated() throws Exception {
        // Testa: T7, o caminho feliz que o conjunto de pares não garante incluir.
        // Como: todos os parâmetros com o valor bom, na fronteira de 20% de bateria.
        // Espera: 201 e veículo RESERVED.
        var testCase= new Case(
                BookingPairwiseCases.PAYMENT, "METHOD",
                BookingPairwiseCases.DEBT, "NONE",
                BookingPairwiseCases.OTHER_BOOKING, "NONE",
                BookingPairwiseCases.VEHICLE_STATE, "AVAILABLE",
                BookingPairwiseCases.BATTERY, "20",
                BookingPairwiseCases.PROFILE, "PERMITTED",
                BookingPairwiseCases.START, "NOW");
        var scenario= new Scenario(testCase);

        scenario.book().andExpect(status().isCreated());

        assertThat(scenario.vehicleState()).isEqualTo("RESERVED");
    }

    private final class Scenario {

        private final Case testCase;
        private final String vehicle;
        private final String email;

        Scenario(Case testCase) {
            this.testCase= testCase;
            var fixtures= new Fixtures(jdbc);
            var client= fixtures.client("Pairwise Org " + UUID.randomUUID());
            if (is(BookingPairwiseCases.PROFILE, "PERMITTED")) {
                fixtures.permissions(client, "E_BIKE:TOURIST", "E_BIKE:RESIDENT");
            } else {
                fixtures.permissions(client, "E_BIKE:RESIDENT");
            }
            var hub= fixtures.hub(client, 10);
            vehicle= fixtures.vehicle(client, hub, "E_BIKE", (String) testCase.get(BookingPairwiseCases.VEHICLE_STATE));
            fixtures.battery(vehicle, Integer.parseInt((String) testCase.get(BookingPairwiseCases.BATTERY)));
            var account= fixtures.user();
            email= Fixtures.emailOf(account);
            if (is(BookingPairwiseCases.PAYMENT, "METHOD")) {
                fixtures.paymentMethod(account);
            }
            if (is(BookingPairwiseCases.DEBT, "UNPAID_FEE")) {
                var other= fixtures.vehicle(client, hub, "E_BIKE", "AVAILABLE");
                fixtures.noShowFee(account, other, hub, Instant.now().minus(Duration.ofHours(1)), "4.00", "UNPAID");
            }
            if (is(BookingPairwiseCases.OTHER_BOOKING, "ACTIVE")) {
                activeBooking(account, fixtures.vehicle(client, hub, "E_BIKE", "RESERVED"), hub);
            }
        }

        private boolean is(String parameter, String value) {
            return testCase.get(parameter).equals(value);
        }

        private void activeBooking(String account, String otherVehicle, String hub) {
            jdbc.sql("""
                    INSERT INTO booking (id, account_id, vehicle_id, hub_id, rule_set_id, user_profile, status, start_at,
                                         hold_until)
                    SELECT ?, ?, v.id, h.id, r.id, 'TOURIST', 'ACTIVE', now(), now() + interval '20 minutes'
                    FROM vehicle v JOIN hub h ON h.code = ? JOIN rule_set r ON r.client_id = v.client_id AND r.valid_to IS NULL
                    WHERE v.code = ?""")
                    .params(UUID.randomUUID(), UUID.fromString(account), hub, otherVehicle)
                    .update();
        }

        ResultActions book() throws Exception {
            return mvc.perform(post("/api/user/bookings").with(csrf()).with(user(email).roles("USER"))
                    .contentType(MediaType.APPLICATION_JSON).content(body()));
        }

        private String body() {
            var start= switch ((String) testCase.get(BookingPairwiseCases.START)) {
                case "IN_2H" -> Instant.now().plus(Duration.ofHours(2));
                case "PAST" -> Instant.now().minus(Duration.ofHours(1));
                case "TOO_FAR" -> Instant.now().plus(Duration.ofHours(25));
                default -> null;
            };
            return start == null
                    ? "{\"vehicleCode\":\"%s\"}".formatted(vehicle)
                    : "{\"vehicleCode\":\"%s\",\"startAt\":\"%s\"}".formatted(vehicle, start);
        }

        String vehicleState() {
            return jdbc.sql("SELECT state FROM vehicle WHERE code = ?").params(vehicle).query(String.class).single();
        }

        int bookingsOfVehicle() {
            return jdbc.sql("""
                            SELECT count(*) FROM booking b JOIN vehicle v ON v.id = b.vehicle_id
                            WHERE v.code = ?""")
                    .params(vehicle).query(Integer.class).single();
        }
    }
}
