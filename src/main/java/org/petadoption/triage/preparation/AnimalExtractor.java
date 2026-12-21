package org.petadoption.triage.preparation;

import org.petadoption.triage.audit.PromptHash;
import org.petadoption.triage.domain.Age;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Limit;
import org.petadoption.triage.guardrail.EvidenceCoherence;
import org.petadoption.triage.guardrail.EvidenceVerifier;
import org.petadoption.triage.guardrail.ProfileConsistency;
import org.petadoption.triage.i18n.Messages;
import org.petadoption.triage.rules.AgeClassifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Animal sheet (free text, FR/EN) → AnimalProfile. A preparation step, run once per animal,
 * before any triage: the triage itself reads the profile as JSON.
 *
 * Carried over from pet-adoption-matcher's AnimalExtractorAgent. One model call with a schema,
 * then code: limits and age are normalized, and every quote is checked against the sheet.
 */
public class AnimalExtractor {

    public static final String CALL = "animal-extractor";
    private static final Logger log = LoggerFactory.getLogger(AnimalExtractor.class);

    private final ChatClient chat;
    private final String systemPrompt;
    private final String systemPromptHash;
    private final EvidenceVerifier verifier = new EvidenceVerifier();

    /**
     * @param model           empty: the default model (spring.ai.openai.chat.options.model)
     * @param reasoningEffort empty: the model's default. "none" turns qwen3's reasoning off;
     *                        measured in pet-adoption-matcher: same values and all quotes, ~5x faster
     */
    public AnimalExtractor(ChatClient.Builder builder, Resource prompt, Messages messages,
                           String model, String reasoningEffort) throws IOException {
        var options = OpenAiChatOptions.builder();
        if (!model.isBlank()) options.model(model);
        if (!reasoningEffort.isBlank()) options.reasoningEffort(reasoningEffort);
        this.chat = builder.defaultOptions(options).build();
        this.systemPrompt = prompt.getContentAsString(StandardCharsets.UTF_8).replace("{language}", messages.languageName());
        this.systemPromptHash = PromptHash.of(systemPrompt);
    }

    public AnimalProfile extract(String id, String sheet) {
        var response = chat.prompt()
                .system(systemPrompt)
                .user(user -> user.text("Animal profile text:\n\n{sheet}").param("sheet", sheet))
                // NATIVE structured output: the schema goes as response_format and the server
                // constrains generation to it, instead of a "please answer in this format" text.
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)
                .call()
                .responseEntity(AnimalProfile.class);

        ModelCallTelemetry.log(CALL, id, response.response(), systemPromptHash);

        AnimalProfile profile = response.entity();
        if (profile == null) {
            throw new IllegalStateException("The extractor returned no valid profile for " + id);
        }
        return verifyEvidence(classifyAge(normalizeLimits(profile.withId(id))), sheet);
    }

    /**
     * Native output guarantees the FORMAT (status is one of three values, value is an integer),
     * not the COHERENCE between the two fields.
     */
    private AnimalProfile normalizeLimits(AnimalProfile profile) {
        Limit minKids = normalize(profile.id(), "minKidsAge", profile.minKidsAge(), 0, 17);
        Limit maxAlone = normalize(profile.id(), "maxHoursAlone", profile.maxHoursAlone(), 1, 24);
        return profile.withLimits(minKids, maxAlone);
    }

    private static Limit normalize(String id, String field, Limit limit, int min, int max) {
        if (limit == null || limit.status() == null) return Limit.UNKNOWN;
        if (!limit.isLimited()) return new Limit(limit.status(), 0);   // value is meaningless here
        if (limit.value() < min || limit.value() > max) {
            // LIMITED with an absurd value (e.g. 0 h alone) is more likely invented than stated:
            // downgraded to UNKNOWN, which the triage reports as "no information".
            log.warn("[{}] {} LIMITED with a value outside {}-{} ({}): treated as UNKNOWN",
                    id, field, min, max, limit.value());
            return Limit.UNKNOWN;
        }
        return limit;
    }

    /** The model reads the age off the text; code turns it into an AgeGroup. */
    private AnimalProfile classifyAge(AnimalProfile profile) {
        Age age = profile.age();
        if (age == null || age.status() == null || !age.isKnown()) {
            age = Age.UNKNOWN;
        } else if (age.months() < 0 || age.months() > 360) {
            log.warn("[{}] age outside 0-360 months ({}): treated as UNKNOWN", profile.id(), age.months());
            age = Age.UNKNOWN;
        }
        return profile.withAge(age, AgeClassifier.classify(profile.species(), age));
    }

    /** Every quote must appear verbatim in the sheet; the others are dropped, with a warning. */
    private AnimalProfile verifyEvidence(AnimalProfile profile, String sheet) {
        var result = verifier.verify(profile.evidence(), sheet);
        result.problems().forEach(problem -> log.warn("[{}] {}", profile.id(), problem));
        AnimalProfile verified = profile.withEvidence(result.valid());
        EvidenceCoherence.check(verified, verified.evidence())
                .forEach(problem -> log.warn("[{}] {}", profile.id(), problem));
        ProfileConsistency.check(verified).forEach(problem -> log.warn("[{}] {}", profile.id(), problem));
        return verified;
    }
}
