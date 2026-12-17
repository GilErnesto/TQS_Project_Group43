package pt.ua.tqs.penedomove.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.tqs.penedomove.telemetry.TelemetryHandler;
import pt.ua.tqs.penedomove.telemetry.TelemetryReading;
import pt.ua.tqs.penedomove.testdata.Fixtures;

@SpringBootTest(properties= "penedomove.metrics.password=test-metrics-secret")
@AutoConfigureMockMvc
@AutoConfigureMetrics
class MetricsEndpointIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private TelemetryHandler telemetry;

    @Test
    void metricsNeedTheMetricsCredentials() throws Exception {
        // Testa: o endpoint /actuator/prometheus só responde com as credenciais de métricas.
        // Como: GET sem credenciais, com palavra-passe errada, e com a sessão de um administrador.
        // Espera: 401 sem credenciais ou com a palavra-passe errada e 403 para o administrador, que não tem o papel de métricas.
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").with(httpBasic("metrics", "wrong"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").with(user("admin@penedomove.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void metricsKeepCsrfProtectionForUnsafeMethods() throws Exception {
        // Testa: a cadeia de segurança das métricas mantém a proteção CSRF.
        // Como: POST em /actuator/prometheus com as credenciais corretas e sem token CSRF.
        // Espera: 403 do filtro CSRF, e não 405 do endpoint, que só aceita GET.
        mvc.perform(post("/actuator/prometheus").with(httpBasic("metrics", "test-metrics-secret")))
                .andExpect(status().isForbidden());
    }

    @Test
    void metricsWithTheRightCredentialsShowTheTelemetryCounter() throws Exception {
        // Testa: o endpoint expõe o contador de leituras de telemetria e as métricas HTTP.
        // Como: envia uma leitura de um veículo novo e faz GET com as credenciais corretas.
        // Espera: 200 em texto Prometheus com penedomove_telemetry_readings_total e jvm_memory_used_bytes.
        var vehicle= new Fixtures(jdbc).vehicle();
        telemetry.handle(new TelemetryReading(vehicle, Instant.now(), 80, 41.5, -7.6, null, true, null));

        mvc.perform(get("/actuator/prometheus").with(httpBasic("metrics", "test-metrics-secret")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("penedomove_telemetry_readings_total")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("jvm_memory_used_bytes")));
    }

    @Test
    void healthStaysPublic() throws Exception {
        // Testa: a saúde da aplicação continua pública (usada pelo smoke test do deploy).
        // Como: GET /actuator/health sem credenciais.
        // Espera: 200.
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
