package pt.ua.tqs.penedomove.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.testdata.Fixtures;

/**
 * AC5 of US8.1: several users book the same vehicle at the same time, each in its own thread and transaction. Real
 * transactions, so the test is not {@code @Transactional}; its data uses random codes and is left behind.
 */
@SpringBootTest
@AutoConfigureMockMvc(print= MockMvcPrint.NONE)
class BookingConcurrencyIT {

    private static final int USERS= 4;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void whenUsersBookTheSameVehicleAtOnceOnlyOneSucceedsAndTheOthersAreToldWhy() throws Exception {
        // Testa: AC5, duas ou mais reservas simultâneas do mesmo veículo.
        // Como: 4 utilizadores com meio de pagamento pedem o mesmo veículo ao mesmo tempo.
        // Espera: um 201 e três 409 com a mensagem clara; só uma reserva ativa para o veículo.
        var fixtures= new Fixtures(jdbc);
        var client= fixtures.client("Booking Race Org " + UUID.randomUUID());
        fixtures.permissions(client, "E_SCOOTER:TOURIST");
        var hub= fixtures.hub(client, 10);
        var vehicle= fixtures.vehicle(client, hub, "E_SCOOTER", "AVAILABLE");
        var start= new CountDownLatch(1);
        var requests= new ArrayList<Callable<Integer>>();
        for (var i= 0; i < USERS; i++) {
            var account= fixtures.user();
            fixtures.paymentMethod(account);
            requests.add(() -> {
                start.await();
                return mvc.perform(post("/api/user/bookings").with(csrf()).with(user(Fixtures.emailOf(account)).roles("USER"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"vehicleCode\":\"%s\"}".formatted(vehicle)))
                        .andReturn().getResponse().getStatus();
            });
        }

        var statuses= new ArrayList<Integer>();
        try (var threads= Executors.newFixedThreadPool(USERS)) {
            var answers= new ArrayList<Future<Integer>>();
            for (var request : requests) {
                answers.add(threads.submit(request));
            }
            start.countDown();
            for (var answer : answers) {
                statuses.add(answer.get(30, TimeUnit.SECONDS));
            }
        }

        assertThat(statuses).containsExactlyInAnyOrderElementsOf(List.of(201, 409, 409, 409));
        var active= jdbc.sql("""
                        SELECT count(*) FROM booking b JOIN vehicle v ON v.id = b.vehicle_id
                        WHERE v.code = ? AND b.status = 'ACTIVE'""")
                .params(vehicle).query(Integer.class).single();
        assertThat(active).isEqualTo(1);
    }
}
