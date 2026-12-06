package pt.ua.tqs.penedomove.acceptance;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * Spring context shared by every scenario, with the Testcontainers database of the integration tests. Isolation
 * between scenarios comes from {@link ScenarioTransaction}.
 */
@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
@Import(ScenarioContext.class)
public class CucumberSpringConfiguration {
}
