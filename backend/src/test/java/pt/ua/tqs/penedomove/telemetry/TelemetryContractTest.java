package pt.ua.tqs.penedomove.telemetry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class TelemetryContractTest {

    private static Schema schema;

    private final TelemetryParser parser= new TelemetryParser();

    @BeforeAll
    static void loadSchema() throws IOException {
        var json= Files.readString(Path.of("..", "contracts", "telemetry.schema.json"));
        schema= SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(json);
    }

    @ParameterizedTest
    @MethodSource("validPayloads")
    void schemaAndParserBothAcceptValidPayloads(String json) {
        assertThat(schemaAccepts(json)).isTrue();
        assertThatCode(() -> parser.parse(json)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @MethodSource("invalidPayloads")
    void schemaAndParserBothRejectInvalidPayloads(String json) {
        assertThat(schemaAccepts(json)).isFalse();
        assertThatThrownBy(() -> parser.parse(json)).isInstanceOf(InvalidTelemetryException.class);
    }

    private static boolean schemaAccepts(String json) {
        try {
            return schema.validate(json, InputFormat.JSON).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static Stream<String> validPayloads() {
        return TelemetrySamples.valid().stream();
    }

    static Stream<String> invalidPayloads() {
        return TelemetrySamples.invalid().stream();
    }
}
