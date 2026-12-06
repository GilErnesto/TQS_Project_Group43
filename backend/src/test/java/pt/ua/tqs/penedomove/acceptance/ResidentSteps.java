package pt.ua.tqs.penedomove.acceptance;

import io.cucumber.java.en.Given;
import pt.ua.tqs.penedomove.resident.ResidentService;

/**
 * Resident status of the logged in user, through the same service the user and the client manager use.
 */
public class ResidentSteps {

    private final ScenarioContext scenario;
    private final ResidentService residents;

    public ResidentSteps(ScenarioContext scenario, ResidentService residents) {
        this.scenario= scenario;
        this.residents= residents;
    }

    @Given("I have a pending resident request for the client of {string}")
    public void iHaveAPendingResidentRequestForTheClientOf(String hubAlias) {
        residents.request(scenario.accountId(), scenario.hub(hubAlias).clientId());
    }

    @Given("I am an approved resident of the client of {string}")
    public void iAmAnApprovedResidentOfTheClientOf(String hubAlias) {
        var clientId= scenario.hub(hubAlias).clientId();
        var request= residents.request(scenario.accountId(), clientId);
        residents.approve(clientId, request.id());
    }
}
