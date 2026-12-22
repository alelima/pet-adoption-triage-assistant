package org.petadoption.triage.agent;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.AgentFindings;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.i18n.Messages;
import org.petadoption.triage.tools.AnalysisInputs;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.core.io.ByteArrayResource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** An empty answer about a letter that says something is a failure, not "nothing to report". The MCP server is real. */
class TriageAgentEmptyAnswerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String EMPTY = "{\"summary\":[],\"attentionPoints\":[],\"interviewQuestions\":[]}";
    private static final String WRITTEN = "{\"summary\":[{\"text\":\"Elle travaille de la maison.\",\"quotes\":[\"je travaille de la maison\"]}],"
            + "\"attentionPoints\":[null],\"interviewQuestions\":[\" \"]}";

    private static final AnalysisInputs INPUTS = AnalysisInputs.read(JSON, Path.of("examples/application-claire.json"),
            Path.of("examples/animal-minou.json"), Path.of("examples/criteria-refuge-a.json"));

    @Test
    void anEmptyAnswerIsAskedForOnceMore() throws IOException {
        ScriptedModel model = new ScriptedModel(EMPTY, WRITTEN);
        AgentFindings findings = agent(model).read(INPUTS);
        assertThat(findings.summary()).hasSize(1);
        assertThat(findings.attentionPoints()).as("null entries are dropped").isEmpty();
        assertThat(findings.interviewQuestions()).as("blank entries are dropped").isEmpty();
        assertThat(model.answers).isEmpty();
    }

    @Test
    void twoEmptyAnswersAreAFailure() throws IOException {
        TriageAgent agent = agent(new ScriptedModel(EMPTY, EMPTY));
        assertThatThrownBy(() -> agent.read(INPUTS)).isInstanceOf(TriageAgent.AgentFailure.class).hasMessageContaining("empty");
    }

    @Test
    void withoutFreeTextAnEmptyAnswerIsRight() throws IOException {
        Application silent = new Application(INPUTS.application().id(), INPUTS.application().animalId(),
                INPUTS.application().applicant(), INPUTS.application().household(), " ", null);
        ScriptedModel model = new ScriptedModel(EMPTY, WRITTEN);
        AgentFindings findings = agent(model).read(new AnalysisInputs(silent, INPUTS.animal(), INPUTS.criteria()));
        assertThat(findings.saysNothing()).isTrue();
        assertThat(model.answers).as("not asked again").hasSize(1);
    }

    private static TriageAgent agent(ChatModel model) throws IOException {
        return new TriageAgent(model, JSON, new ByteArrayResource("Test prompt, in {language}.".getBytes()),
                Messages.forTag("fr-CA"), "", "", 4, Duration.ofSeconds(60), Duration.ofSeconds(30), "");
    }

    /** Reads the application through the tool, then writes the given answers in order. */
    private static final class ScriptedModel implements ChatModel {

        private final Deque<String> answers;

        ScriptedModel(String... answers) {
            this.answers = new ArrayDeque<>(List.of(answers));
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            boolean reading = prompt.getOptions() instanceof ToolCallingChatOptions options
                    && options.getToolCallbacks() != null && !options.getToolCallbacks().isEmpty();
            boolean hasRead = prompt.getInstructions().stream().anyMatch(ToolResponseMessage.class::isInstance);
            AssistantMessage message = !reading ? new AssistantMessage(answers.removeFirst())
                    : hasRead ? new AssistantMessage("Read.")
                    : AssistantMessage.builder().content("").toolCalls(List.of(
                            new AssistantMessage.ToolCall("1", "function", TriageAgent.READ_APPLICATION, "{}"))).build();
            return new ChatResponse(List.of(new Generation(message)));
        }

        @Override
        public ChatOptions getDefaultOptions() {
            return OpenAiChatOptions.builder().model("scripted").build();
        }
    }
}
