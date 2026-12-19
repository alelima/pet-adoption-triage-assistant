package org.petadoption.triage.agent;

import org.junit.jupiter.api.Test;
import org.springframework.ai.openai.OpenAiChatOptions;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** The agent's options must never lose the configured model: the client would pick its own. */
class TriageAgentOptionsTest {

    private final OpenAiChatOptions configured = OpenAiChatOptions.builder()
            .model("qwen3.8").temperature(0.0).timeout(Duration.ofMinutes(5)).build();

    @Test
    void theConfiguredModelAndTemperatureAreKept() {
        OpenAiChatOptions options = TriageAgent.optionsFrom(configured, "", "none").build();
        assertThat(options.getModel()).isEqualTo("qwen3.8");
        assertThat(options.getTemperature()).isEqualTo(0.0);
        assertThat(options.getReasoningEffort()).isEqualTo("none");
    }

    @Test
    void anAgentModelReplacesOnlyTheModel() {
        OpenAiChatOptions options = TriageAgent.optionsFrom(configured, "llama3.1:8b", "").build();
        assertThat(options.getModel()).isEqualTo("llama3.1:8b");
        assertThat(options.getTemperature()).isEqualTo(0.0);
    }
}
