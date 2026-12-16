package pt.ua.tqs.penedomove.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

public class HubMapSteps {

    private final ScenarioContext scenario;
    private final MockMvc mvc;

    public HubMapSteps(ScenarioContext scenario, MockMvc mvc) {
        this.scenario= scenario;
        this.mvc= mvc;
    }

    @When("I open the hub map")
    public void iOpenTheHubMap() throws Exception {
        scenario.lastResult(mvc.perform(get("/api/user/hubs/map").session(scenario.session())).andReturn());
    }

    @When("I open the hub map of the client of {string}")
    public void iOpenTheHubMapOfTheClientOf(String hubAlias) throws Exception {
        var request= get("/api/user/hubs/map")
                .param("clientId", scenario.hub(hubAlias).clientId())
                .session(scenario.session());
        scenario.lastResult(mvc.perform(request).andReturn());
    }

    @When("I select the hub {string} on the map")
    public void iSelectTheHubOnTheMap(String hubAlias) throws Exception {
        var request= get("/api/user/vehicles/search")
                .param("hubCode", scenario.hub(hubAlias).code())
                .session(scenario.session());
        scenario.lastResult(mvc.perform(request).andReturn());
    }

    @Then("the map shows these hubs:")
    public void theMapShowsTheseHubs(DataTable expected) throws Exception {
        var shown= hubsOfThisScenario().stream()
                .map(hub -> List.of(
                        aliasOf(hub),
                        String.valueOf(availableOf(hub).get("E_BIKE")),
                        String.valueOf(availableOf(hub).get("E_SCOOTER"))))
                .toList();

        assertThat(shown).containsExactlyInAnyOrderElementsOf(expected.cells().subList(1, expected.height()));
    }

    @Then("the map shows the hub {string} but not {string}")
    public void theMapShowsTheHubButNot(String shownAlias, String hiddenAlias) throws Exception {
        assertThat(hubsOfThisScenario()).extracting(this::aliasOf)
                .contains(shownAlias)
                .doesNotContain(hiddenAlias);
    }

    private List<Map<String, Object>> hubsOfThisScenario() throws Exception {
        var response= scenario.lastResult().getResponse();
        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        List<Map<String, Object>> every= JsonPath.read(response.getContentAsString(StandardCharsets.UTF_8), "$");
        return every.stream()
                .filter(hub -> scenario.hubWithCode((String) hub.get("code")).isPresent())
                .toList();
    }

    private String aliasOf(Map<String, Object> hub) {
        return scenario.hubWithCode((String) hub.get("code")).orElseThrow().alias();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> availableOf(Map<String, Object> hub) {
        return (Map<String, Object>) hub.get("available");
    }
}
