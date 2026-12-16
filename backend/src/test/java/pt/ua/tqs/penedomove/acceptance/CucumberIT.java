package pt.ua.tqs.penedomove.acceptance;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.JUNIT_PLATFORM_NAMING_STRATEGY_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.PLUGIN_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/**
 * Runs every Gherkin feature under src/test/resources/features as part of the failsafe integration tests.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features")
@ConfigurationParameter(key= GLUE_PROPERTY_NAME, value= "pt.ua.tqs.penedomove.acceptance")
@ConfigurationParameter(key= PLUGIN_PROPERTY_NAME, value= "summary, json:target/cucumber-reports/cucumber.json")
@ConfigurationParameter(key= JUNIT_PLATFORM_NAMING_STRATEGY_PROPERTY_NAME, value= "long")
public class CucumberIT {
}
