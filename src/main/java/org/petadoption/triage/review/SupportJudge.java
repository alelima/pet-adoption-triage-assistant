package org.petadoption.triage.review;

import org.petadoption.triage.audit.PromptHash;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.MinimizedApplication;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.i18n.Messages;
import org.petadoption.triage.preparation.ModelCallTelemetry;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;

import tools.jackson.core.type.TypeReference;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

/**
 * The reviewer's layer 2: does the source of a claim support it? One call per statement, with no
 * tools and no conversation: only the statement, its quotes, and what the agent could read (the
 * minimized text, the form facts, the animal's profile). It never sees the agent's prompt or
 * reasoning, or the applicant's identity.
 *
 * It needs the whole text for one kind of claim: "the letter does not mention children" is about
 * what is absent, and no quote shows an absence.
 */
public class SupportJudge implements SupportCheck {

    public static final String CALL = "support-judge";

    private final ChatClient chat;
    private final String systemPrompt;
    private final String systemPromptHash;
    private final JsonMapper json;

    /** @param model empty: the default model, so the reviewer and the agent can be different models */
    public SupportJudge(ChatClient.Builder builder, Resource prompt, Messages messages, JsonMapper json,
                        String model, String reasoningEffort) throws IOException {
        var options = OpenAiChatOptions.builder();
        if (!model.isBlank()) options.model(model);
        if (!reasoningEffort.isBlank()) options.reasoningEffort(reasoningEffort);
        this.chat = builder.defaultOptions(options).build();
        this.systemPrompt = prompt.getContentAsString(StandardCharsets.UTF_8).replace("{language}", messages.languageName());
        this.systemPromptHash = PromptHash.of(systemPrompt);
        this.json = json;
    }

    @Override
    public SupportJudgement judge(String subject, Statement statement, AttentionCategory category,
                                  MinimizedApplication application, AnimalProfile animal) {
        String quotes = statement.quotes().stream().map(quote -> "<quote>" + quote + "</quote>")
                .collect(Collectors.joining("\n"));
        // Parameters, not string formatting: the texts and the form JSON contain braces.
        String kind = category == null ? "summary statement" : "point of attention, category " + category;
        var response = chat.prompt().system(systemPrompt)
                .user(message -> message.text("""
                        Statement ({kind}):
                        <statement>{statement}</statement>

                        Quotes given as its support:
                        {quotes}

                        The whole free text the quotes come from:
                        <text>{text}</text>

                        Facts declared in the form:
                        <form>{form}</form>

                        The animal's profile:
                        <animal>{animal}</animal>
                        """).param("kind", kind).param("statement", statement.text()).param("quotes", quotes)
                        .param("text", application.freeText())
                        .param("form", json.writeValueAsString(application.household())).param("animal", json.writeValueAsString(facts(animal))))
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)
                .call().responseEntity(SupportJudgement.class);
        ModelCallTelemetry.log(CALL, subject, response.response(), systemPromptHash);
        SupportJudgement judgement = response.entity();
        if (judgement == null || judgement.verdict() == null) {
            throw new IllegalStateException("The support check returned no verdict");
        }
        return judgement;
    }

    /** With the sheet's own words (evidence): the agent reads them too, and they say more ("twice a day") than the fields. */
    private Map<String, Object> facts(AnimalProfile animal) {
        Map<String, Object> facts = new LinkedHashMap<>(json.convertValue(animal, new TypeReference<Map<String, Object>>() {}));
        facts.keySet().removeAll(List.of("id", "sourceLanguage"));
        return facts;
    }
}
