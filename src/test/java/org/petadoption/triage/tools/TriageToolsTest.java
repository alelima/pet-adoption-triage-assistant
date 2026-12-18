package org.petadoption.triage.tools;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.guardrail.ApplicationMinimizer;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TriageToolsTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private AnalysisInputs example() {
        return AnalysisInputs.read(json, Path.of("examples/application-claire.json"),
                Path.of("examples/animal-minou.json"), Path.of("examples/criteria-refuge-a.json"));
    }

    @Test
    void readApplicationReturnsTheMinimizedApplication() {
        var tools = new TriageTools(example(), new ApplicationMinimizer());
        String returned = json.writeValueAsString(tools.readApplication());
        assertThat(returned).doesNotContain("Claire", "Tremblay", "claire@example.org", "555-0142", "applicant")
                .contains("\"applicationId\":\"n01-claire-minou\"", "motivationLetter");
    }

    @Test
    void noToolTakesAnArgument() {
        // An id or a path parameter would let a text steer the agent to another application.
        assertThat(Arrays.stream(TriageTools.class.getDeclaredMethods()).filter(method -> method.getName().startsWith("read")))
                .hasSize(3).allSatisfy((Method method) -> assertThat(method.getParameterCount()).as(method.getName()).isZero());
    }

    @Test
    void inputsForDifferentAnimalsAreRefused() {
        assertThatThrownBy(() -> AnalysisInputs.read(json, Path.of("examples/application-claire.json"),
                Path.of("src/test/resources/eval/animals/rocky.json"), Path.of("examples/criteria-refuge-a.json")))
                .hasMessageContaining("'minou'");
    }
}
