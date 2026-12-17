package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.tqs.penedomove.vehicle.VehicleType;

public class ClientDashboardSteps {

    private static final Instant BEFORE_EVERYTHING= Instant.parse("2026-11-01T00:00:00Z");

    private final ScenarioContext scenario;
    private final MockMvc mvc;
    private String period;
    private String date;
    private String format;

    public ClientDashboardSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @Given("the {vehicleType} at {string} rode {int} minutes on {word} at {word}")
    public void theVehicleRode(VehicleType type, String hubAlias, int minutes, String day, String time) {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var start= Instant.parse(day + "T" + time + ":00Z");
        scenario.fixtures().trip(vehicle.code(), vehicle.hub().code(), vehicle.hub().code(), start,
                start.plus(Duration.ofMinutes(minutes)));
    }

    @Given("the client of {string} has the SLA targets {int}% availability and {int}% tickets closed within the SLA")
    public void theClientHasTheSlaTargets(String hubAlias, int availability, int tickets) {
        scenario.fixtures().slaTargets(scenario.hub(hubAlias).clientId(), availability, tickets);
    }

    @Given("the {vehicleType} at {string} was available until {word} at {word}")
    public void theVehicleWasAvailableUntil(VehicleType type, String hubAlias, String day, String time) {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        scenario.fixtures().createdAt(vehicle.code(), BEFORE_EVERYTHING);
        scenario.fixtures().stateChange(vehicle.code(), "AVAILABLE", "UNAVAILABLE", vehicle.hub().code(),
                Instant.parse(day + "T" + time + ":00Z"));
    }

    @Given("{int} tickets of the {vehicleType} at {string} were due on {word}, {int} of them closed before their deadline")
    public void ticketsWereDue(int due, VehicleType type, String hubAlias, String day, int inTime) {
        var vehicle= scenario.onlyVehicle(type, hubAlias);
        var deadline= Instant.parse(day + "T12:00:00Z");
        for (var i= 0; i < due; i++) {
            var closedAt= i < inTime ? deadline.minus(Duration.ofHours(1)) : deadline.plus(Duration.ofHours(1));
            scenario.fixtures().ticket(vehicle.code(), deadline, closedAt);
        }
    }

    @When("I open the KPIs of the {word} containing {word}")
    public void iOpenTheKpis(String period, String date) throws Exception {
        this.period= period;
        this.date= date;
        scenario.lastResult(dashboard("/api/client/kpis"));
    }

    @When("I open the SLA of the {word} containing {word}")
    public void iOpenTheSla(String period, String date) throws Exception {
        this.period= period;
        this.date= date;
        scenario.lastResult(dashboard("/api/client/sla"));
    }

    @When("I export the KPIs of the {word} containing {word} as {word}")
    public void iExportTheKpis(String period, String date, String format) throws Exception {
        this.period= period;
        this.date= date;
        this.format= format;
        scenario.lastResult(mvc.perform(get("/api/client/kpis/export")
                        .param("period", period.toUpperCase(Locale.ROOT)).param("date", date)
                        .param("format", format).session(scenario.session()))
                .andReturn());
    }

    @Then("the KPIs show {int} trip(s) and {int} minutes of use in total")
    public void theKpisShowTheTotal(int trips, int minutes) throws Exception {
        var json= body(ok());
        assertThat(((Number) JsonPath.read(json, "$.total.trips")).intValue()).isEqualTo(trips);
        assertThat(((Number) JsonPath.read(json, "$.total.minutesInUse")).intValue()).isEqualTo(minutes);
    }

    @Then("the KPIs show {int} trip(s) and {int} minutes of use at the hub {string}")
    public void theKpisShowTheHub(int trips, int minutes, String hubAlias) throws Exception {
        var row= row(body(ok()), "$.byHub[?(@.hubCode=='%s')]".formatted(scenario.hub(hubAlias).code()));
        assertThat(((Number) row.get("trips")).intValue()).isEqualTo(trips);
        assertThat(((Number) row.get("minutesInUse")).intValue()).isEqualTo(minutes);
    }

    @Then("the KPIs show {int} trip(s) and {int} minutes of use for {vehicleType}s")
    public void theKpisShowTheType(int trips, int minutes, VehicleType type) throws Exception {
        var row= row(body(ok()), "$.byVehicleType[?(@.vehicleType=='%s')]".formatted(type.name()));
        assertThat(((Number) row.get("trips")).intValue()).isEqualTo(trips);
        assertThat(((Number) row.get("minutesInUse")).intValue()).isEqualTo(minutes);
    }

    @Then("the utilization rate of the hub {string} is above 0 and at most 1")
    public void theHubRateIsAboveZero(String hubAlias) throws Exception {
        var row= row(body(ok()), "$.byHub[?(@.hubCode=='%s')]".formatted(scenario.hub(hubAlias).code()));
        assertThat(((Number) row.get("utilizationRate")).doubleValue()).isGreaterThan(0).isLessThanOrEqualTo(1);
    }

    @Then("the utilization rate of {vehicleType}s is above 0 and at most 1")
    public void theTypeRateIsAboveZero(VehicleType type) throws Exception {
        var row= row(body(ok()), "$.byVehicleType[?(@.vehicleType=='%s')]".formatted(type.name()));
        assertThat(((Number) row.get("utilizationRate")).doubleValue()).isGreaterThan(0).isLessThanOrEqualTo(1);
    }

    @Then("the availability of the hub {string} is {double}%")
    public void theAvailabilityIs(String hubAlias, double percent) throws Exception {
        var row= row(body(ok()), "$.hubs[?(@.hubCode=='%s')]".formatted(scenario.hub(hubAlias).code()));
        assertThat(((Number) row.get("availabilityPct")).doubleValue()).isEqualTo(percent);
    }

    @Then("the availability of the hub {string} is highlighted as below the SLA")
    public void theAvailabilityIsHighlighted(String hubAlias) throws Exception {
        var row= row(body(ok()), "$.hubs[?(@.hubCode=='%s')]".formatted(scenario.hub(hubAlias).code()));
        assertThat(row.get("belowTarget")).isEqualTo(true);
    }

    @Then("the availability of the hub {string} is not highlighted")
    public void theAvailabilityIsNotHighlighted(String hubAlias) throws Exception {
        var row= row(body(ok()), "$.hubs[?(@.hubCode=='%s')]".formatted(scenario.hub(hubAlias).code()));
        assertThat(row.get("belowTarget")).isEqualTo(false);
    }

    @Then("{int} tickets were due and {double}% of them were closed within the SLA")
    public void theTicketsWereDue(int due, double percent) throws Exception {
        var json= body(ok());
        assertThat(((Number) JsonPath.read(json, "$.tickets.due")).intValue()).isEqualTo(due);
        assertThat(((Number) JsonPath.read(json, "$.tickets.withinSlaPct")).doubleValue()).isEqualTo(percent);
    }

    @Then("the tickets closed within the SLA are highlighted as below the SLA")
    public void theTicketsAreHighlighted() throws Exception {
        assertThat((Boolean) JsonPath.read(body(ok()), "$.tickets.belowTarget")).isTrue();
    }

    @Then("the tickets closed within the SLA are not highlighted")
    public void theTicketsAreNotHighlighted() throws Exception {
        assertThat((Boolean) JsonPath.read(body(ok()), "$.tickets.belowTarget")).isFalse();
    }

    @Then("the targets shown are {int}% availability and {int}% tickets closed within the SLA")
    public void theTargetsShownAre(int availability, int tickets) throws Exception {
        var json= body(ok());
        assertThat(((Number) JsonPath.read(json, "$.targets.availabilityPct")).doubleValue()).isEqualTo(availability);
        assertThat(((Number) JsonPath.read(json, "$.targets.ticketsWithinSlaPct")).doubleValue()).isEqualTo(tickets);
    }

    @Then("the request is refused as invalid")
    public void theRequestIsRefused() {
        assertThat(scenario.lastResult().getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    @Then("the request is refused as invalid with a message")
    public void theRequestIsRefusedWithAMessage() throws Exception {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat((String) JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.message")).isNotBlank();
    }

    @Then("the file is a {word} file named {string}")
    public void theFileIsNamed(String kind, String name) {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(response.getContentType()).startsWith("CSV".equals(kind) ? "text/csv" : "application/pdf");
        assertThat(response.getHeader("Content-Disposition")).isEqualTo("attachment; filename=\"%s\"".formatted(name));
    }

    @Then("the file shows the same KPIs as the dashboard of that period")
    public void theFileShowsTheSameKpis() throws Exception {
        var file= scenario.lastResult().getResponse();
        assertThat(file.getStatus()).isEqualTo(HttpStatus.OK.value());
        var dashboard= body(dashboard("/api/client/kpis"));
        var total= "%s;%s;%s".formatted(JsonPath.read(dashboard, "$.total.trips"),
                JsonPath.read(dashboard, "$.total.minutesInUse"), number(JsonPath.read(dashboard, "$.total.utilizationRate")));
        List<Map<String, Object>> hubs= JsonPath.read(dashboard, "$.byHub");
        if ("PDF".equals(format)) {
            var text= pdfText(file.getContentAsByteArray());
            assertThat(text).contains("Utilização total");
            for (var part : total.split(";")) {
                assertThat(text).contains(part);
            }
            for (var hub : hubs) {
                assertThat(text).contains((String) hub.get("hubCode"));
            }
            return;
        }
        var csv= new String(file.getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csv).contains("\r\n" + total + "\r\n");
        for (var hub : hubs) {
            assertThat(csv).contains("\r\n%s;%s;%s;%s;%s\r\n".formatted(hub.get("hubCode"), hub.get("hubName"),
                    hub.get("trips"), hub.get("minutesInUse"), number(hub.get("utilizationRate"))));
        }
    }

    private MvcResult dashboard(String path) throws Exception {
        return mvc.perform(get(path).param("period", period.toUpperCase(Locale.ROOT)).param("date", date)
                        .session(scenario.session()))
                .andReturn();
    }

    private MvcResult ok() {
        var result= scenario.lastResult();
        assertThat(result.getResponse().getStatus()).as("the dashboard request").isEqualTo(HttpStatus.OK.value());
        return result;
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static Map<String, Object> row(String json, String path) {
        List<Map<String, Object>> rows= JsonPath.read(json, path);
        assertThat(rows).as("rows of %s", path).hasSize(1);
        return rows.getFirst();
    }

    private static String number(Object value) {
        return BigDecimal.valueOf(((Number) value).doubleValue()).toPlainString().replace('.', ',');
    }

    private static String pdfText(byte[] pdf) throws IOException {
        try (var reader= new PdfReader(pdf)) {
            var extractor= new PdfTextExtractor(reader);
            var text= new StringBuilder();
            for (var page= 1; page <= reader.getNumberOfPages(); page++) {
                text.append(extractor.getTextFromPage(page)).append('\n');
            }
            return text.toString();
        }
    }
}
