package org.petadoption.triage.audit;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.petadoption.triage.cli.TriageCommand;
import org.petadoption.triage.domain.Applicant;
import org.petadoption.triage.domain.Application;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A whole analyze run (rules, the agent through the real MCP server, both reviewer layers, the
 * audit) with a fake model, and every log line at DEBUG captured: none may carry the applicant's
 * name, contact, age or any piece of the letter or the notes. The audit record must carry what
 * went to the model, minimized, and nothing else personal.
 */
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",        // no OpenAI client: the fake below is the only model
        "logging.level.root=DEBUG",
        "triage.analyzer=agent",
        "triage.audit.folder=target/audit-test"})
class PersonalDataInLogsTest {

    private static final String LETTER = "Je travaille comme horticultrice au jardin botanique trois jours par semaine. "
            + "Le reste du temps, je suis à la maison avec mes deux perruches ondulées.";
    private static final String NOTES = "Elle précise que les perruches vivent dans une volière fermée au sous-sol.";
    private static final String QUOTE = "je suis à la maison avec mes deux perruches ondulées";
    private static final Applicant APPLICANT = new Applicant("Zéphirine Quintal-Aubry", "zephirine.qa@example.org",
            "514-555-0199", 47);

    @TempDir static Path folder;

    @Autowired TriageCommand command;
    @Autowired JsonMapper json;

    private final ListAppender<ILoggingEvent> captured = new ListAppender<>();
    private final Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

    @BeforeEach
    void capture() {
        captured.start();
        root.addAppender(captured);
        root.setLevel(Level.DEBUG);
    }

    @AfterEach
    void release() {
        root.detachAppender(captured);
    }

    @Test
    void aWholeAnalysisLogsNoPersonalDataAndAuditsWhatWentToTheModel() throws Exception {
        Path application = folder.resolve("application.json");
        Application example = json.readValue(Path.of("examples/application-claire.json").toFile(), Application.class);
        json.writeValue(application.toFile(), new Application("p01-test", example.animalId(), APPLICANT,
                example.household(), LETTER, NOTES));

        command.run("analyze", "--application", application.toString(), "--animal", "examples/animal-minou.json",
                "--criteria", "examples/criteria-refuge-a.json", "--out", folder.resolve("out").toString());

        List<String> lines = captured.list.stream().map(event -> event.getFormattedMessage()
                + (event.getThrowableProxy() == null ? "" : " " + event.getThrowableProxy().getMessage())).toList();
        assertThat(lines).as("the run was logged at all").anyMatch(line -> line.contains("call=triage-agent-write"));
        for (String secret : personalData()) {
            assertThat(lines).as("no log line carries %s", secret).noneMatch(line -> line.toLowerCase().contains(secret.toLowerCase()));
        }

        Path record = Files.list(Path.of("target/audit-test")).filter(path -> path.toString().contains("p01-test"))
                .findFirst().orElseThrow();
        try {
            assertThat(Files.getPosixFilePermissions(record)).isEqualTo(PosixFilePermissions.fromString("rw-------"));
            JsonNode audited = json.readTree(record.toFile());
            assertThat(audited.get("modelInput").get("motivationLetter").asString()).isEqualTo(LETTER);
            assertThat(audited.get("toolsCalled").toString()).contains("read_application", "read_animal_profile");
            assertThat(audited.get("modelCalls").findValuesAsString("call"))
                    .containsExactly("triage-agent-read", "triage-agent-read", "triage-agent-write", "support-judge");
            assertThat(audited.get("modelCalls").findValuesAsString("systemPromptHash")).allMatch(hash -> hash.startsWith("sha256:"));
            assertThat(audited.get("analysis").get("review").get(0).get("status").asString()).isEqualTo("SUPPORTED");
            String recordText = Files.readString(record);
            assertThat(recordText).as("the audit holds the minimized input: no identity")
                    .doesNotContain("Zéphirine", "Quintal", "zephirine.qa", "514-555-0199", "\"age\" : 47");
        } finally {
            Files.delete(record);
        }
    }

    /** The identity, then every piece of free text longer than a few words. */
    private static List<String> personalData() {
        List<String> secrets = new ArrayList<>(List.of("Zéphirine", "Quintal", "zephirine.qa@example.org", "514-555-0199"));
        Stream.of(LETTER, NOTES).flatMap(text -> Arrays.stream(text.split("[.,]")))
                .map(String::trim).filter(piece -> piece.split(" ").length >= 4).forEach(secrets::add);
        secrets.add("horticultrice");
        secrets.add("perruches");
        return secrets;
    }

    /**
     * Plays the model's part: asks for the three tools, then writes findings quoting the letter;
     * as the reviewer's judge, finds the quote supportive.
     */
    @TestConfiguration
    static class FakeModel {

        @Bean
        ChatModel chatModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    List<Message> messages = prompt.getInstructions();
                    String system = messages.stream().filter(SystemMessage.class::isInstance).map(Message::getText)
                            .findFirst().orElse("");
                    boolean tools = prompt.getOptions() instanceof ToolCallingChatOptions options
                            && options.getToolCallbacks() != null && !options.getToolCallbacks().isEmpty();
                    if (system.startsWith("You check ONE statement")) {
                        return answer("{\"reason\":\"La citation le dit.\",\"verdict\":\"SUPPORTED\"}");
                    }
                    if (tools && messages.stream().noneMatch(ToolResponseMessage.class::isInstance)) {
                        return respond(AssistantMessage.builder().content("").toolCalls(List.of(
                                new AssistantMessage.ToolCall("1", "function", "read_application", "{}"),
                                new AssistantMessage.ToolCall("2", "function", "read_animal_profile", "{}"),
                                new AssistantMessage.ToolCall("3", "function", "read_shelter_criteria", "{}"))).build());
                    }
                    if (tools) return answer("J'ai lu la candidature.");
                    return answer("""
                            {"summary":[{"text":"L'applicante est souvent à la maison.","quotes":["%s"]}],
                             "attentionPoints":[],"interviewQuestions":["Comment se passent vos journées ?"]}""".formatted(QUOTE));
                }

                @Override
                public ChatOptions getDefaultOptions() {
                    return OpenAiChatOptions.builder().model("fake-model").build();
                }

                private ChatResponse answer(String text) {
                    return respond(AssistantMessage.builder().content(text).build());
                }

                private ChatResponse respond(AssistantMessage message) {
                    return new ChatResponse(List.of(new Generation(message)),
                            ChatResponseMetadata.builder().model("fake-model").usage(new DefaultUsage(100, 20)).build());
                }
            };
        }
    }
}
