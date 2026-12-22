package org.petadoption.triage.agent;

import org.petadoption.triage.audit.AuditTrail;
import org.petadoption.triage.audit.PromptHash;
import org.petadoption.triage.domain.AgentFindings;
import org.petadoption.triage.i18n.Messages;
import org.petadoption.triage.preparation.ModelCallTelemetry;
import org.petadoption.triage.tools.AnalysisInputs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.openai.OpenAiChatModel.ResponseFormat;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The one LLM agent. It reads the free text through the MCP tools and writes the summary, the
 * points of attention and the questions. It cannot change a criterion: the rules own them.
 *
 * Two phases, because a schema and tools do not mix: with the JSON schema on, qwen3 (through
 * Ollama's OpenAI-compatible API) answered at once, without calling any tool, and described an
 * application it had never read.
 * 1. Reading: tools on, no schema. The loop is this code's, not hidden in a client: it caps the
 *    rounds, and it knows which tools were called.
 * 2. Writing: schema on, no tools, on the same conversation.
 * The answer is refused when the agent never read the application. An empty answer about an
 * application that has free text is asked for once more, then refused too: qwen3 sometimes reads
 * everything and writes an empty JSON, which would look like "nothing to report".
 */
public class TriageAgent {

    public static final String CALL = "triage-agent";
    static final String READ_APPLICATION = "read_application";
    private static final Logger log = LoggerFactory.getLogger(TriageAgent.class);

    private final ChatModel chatModel;
    private final JsonMapper json;
    private final String systemPrompt;
    private final String systemPromptHash;
    private final String model;
    private final String reasoningEffort;
    private final int maxToolRounds;
    private final Duration startupTimeout;
    private final Duration toolTimeout;
    private final String serverLog;
    private final BeanOutputConverter<AgentFindings> converter = new BeanOutputConverter<>(AgentFindings.class);

    public TriageAgent(ChatModel chatModel, JsonMapper json, Resource prompt, Messages messages, String model,
                       String reasoningEffort, int maxToolRounds, Duration startupTimeout, Duration toolTimeout,
                       String serverLog) throws IOException {
        this.chatModel = chatModel;
        this.json = json;
        this.systemPrompt = prompt.getContentAsString(StandardCharsets.UTF_8).replace("{language}", messages.languageName());
        this.systemPromptHash = PromptHash.of(systemPrompt);
        this.model = model;
        this.reasoningEffort = reasoningEffort;
        this.maxToolRounds = maxToolRounds;
        this.startupTimeout = startupTimeout;
        this.toolTimeout = toolTimeout;
        this.serverLog = serverLog;
    }

    public AgentFindings read(AnalysisInputs inputs) {
        String subject = inputs.application().id();
        try (var server = new McpServerProcess(inputs, json, startupTimeout, toolTimeout, serverLog)) {
            Map<String, ToolCallback> tools = Arrays.stream(new SyncMcpToolCallbackProvider(server.client()).getToolCallbacks())
                    .collect(Collectors.toMap(tool -> tool.getToolDefinition().name(), Function.identity()));

            List<Message> conversation = new ArrayList<>(List.of(new SystemMessage(systemPrompt),
                    new UserMessage("Read the application with the tools, then I will ask you for the analysis.")));
            Set<String> called = new LinkedHashSet<>();
            OpenAiChatOptions reading = options().toolCallbacks(List.copyOf(tools.values())).build();

            for (int round = 1; round <= maxToolRounds; round++) {
                ChatResponse response = chatModel.call(new Prompt(conversation, reading));
                ModelCallTelemetry.log(CALL + "-read", subject, response, systemPromptHash);
                AssistantMessage answer = response.getResult().getOutput();
                conversation.add(answer);
                if (!answer.hasToolCalls()) break;
                List<ToolResponseMessage.ToolResponse> results = new ArrayList<>();
                for (AssistantMessage.ToolCall toolCall : answer.getToolCalls()) {
                    results.add(new ToolResponseMessage.ToolResponse(toolCall.id(), toolCall.name(), execute(tools, toolCall)));
                    called.add(toolCall.name());
                    AuditTrail.recordToolCall(toolCall.name());
                }
                conversation.add(ToolResponseMessage.builder().responses(results).build());
            }
            // Names only: never what the tools returned.
            log.info("[{}] tools called: {}", subject, called);
            if (!called.contains(READ_APPLICATION)) {
                throw new AgentFailure("The agent did not read the application (tools called: %s)".formatted(called));
            }

            conversation.add(new UserMessage("Now write the analysis of the application you read, following the "
                    + "instructions, as JSON in the given schema."));
            ResponseFormat format = ResponseFormat.builder().type(ResponseFormat.Type.JSON_SCHEMA)
                    .jsonSchema(converter.getJsonSchema()).build();
            OpenAiChatOptions writing = options().responseFormat(format).build();
            boolean hasFreeText = !inputs.application().freeText().isBlank();
            AgentFindings findings = write(conversation, writing, subject);
            if (hasFreeText && findings.saysNothing()) {
                log.warn("[{}] the agent wrote an empty analysis; asking once more", subject);
                conversation.add(new UserMessage("That analysis is empty, but the application has free text. Write the "
                        + "analysis again, with what the text says, following the instructions."));
                findings = write(conversation, writing, subject);
                if (findings.saysNothing()) throw new AgentFailure("The agent wrote an empty analysis twice");
            }
            return findings;
        } catch (AgentFailure failure) {
            throw failure;
        } catch (IOException | RuntimeException failure) {
            // The server did not start, a call timed out, the model answered something unusable:
            // this analysis has no agent part, and the caller decides (the eval grades the rules alone).
            // The type only: an exception message may echo a request.
            throw new AgentFailure("The agent failed: " + failure.getClass().getSimpleName());
        }
    }

    /** One writing call. The answer joins the conversation, so a second request can refer to it. */
    private AgentFindings write(List<Message> conversation, OpenAiChatOptions writing, String subject) {
        ChatResponse written = chatModel.call(new Prompt(conversation, writing));
        ModelCallTelemetry.log(CALL + "-write", subject, written, systemPromptHash);
        AssistantMessage answer = written.getResult().getOutput();
        conversation.add(answer);
        AgentFindings findings = converter.convert(answer.getText());
        if (findings == null) throw new AgentFailure("The agent wrote no analysis");
        return findings;
    }

    private static String execute(Map<String, ToolCallback> tools, AssistantMessage.ToolCall toolCall) {
        ToolCallback tool = tools.get(toolCall.name());
        // An unknown name is answered, not thrown: the model may recover on the next round.
        if (tool == null) return "{\"error\":\"unknown tool " + toolCall.name() + "\"}";
        return tool.call(toolCall.arguments() == null || toolCall.arguments().isBlank() ? "{}" : toolCall.arguments());
    }

    private OpenAiChatOptions.Builder options() {
        return optionsFrom(chatModel.getDefaultOptions(), model, reasoningEffort);
    }

    /**
     * Starts from the configured defaults (model, temperature, timeout) and changes only what this
     * agent sets. Options built from scratch do not inherit them: the client then falls back to
     * its own built-in model, so a request meant for the local qwen3.8 was sent for "gpt-5-mini".
     */
    static OpenAiChatOptions.Builder optionsFrom(ChatOptions defaults, String model, String reasoningEffort) {
        if (!(defaults instanceof OpenAiChatOptions configured)) {
            throw new IllegalStateException("Expected the OpenAI-compatible chat model, got " + defaults);
        }
        var options = configured.mutate();
        if (!model.isBlank()) options.model(model);
        if (!reasoningEffort.isBlank()) options.reasoningEffort(reasoningEffort);
        return options;
    }

    /** The agent could not produce an analysis. The rules' part still stands on its own. */
    public static class AgentFailure extends RuntimeException {
        public AgentFailure(String message) {
            super(message);
        }
    }
}
