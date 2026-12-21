package org.petadoption.triage.preparation;

import org.petadoption.triage.audit.AuditTrail;
import org.petadoption.triage.audit.ModelCall;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatResponse;

/**
 * One log line per model call: what was called, which model answered, and the tokens. Never
 * the prompt or the answer: those can hold personal data, and they belong in the audit log
 * (step 5), not in a debug log.
 */
public final class ModelCallTelemetry {

    public static final String LOGGER = "org.petadoption.triage.telemetry";
    private static final Logger log = LoggerFactory.getLogger(LOGGER);

    private ModelCallTelemetry() {}

    public static void log(String call, String subject, ChatResponse response) {
        log(call, subject, response, null);
    }

    /**
     * Logs the call (identifiers and counts only) and records it in the analysis's audit trail,
     * when one is open.
     *
     * @param systemPromptHash {@link org.petadoption.triage.audit.PromptHash} of the system prompt, for the audit
     */
    public static void log(String call, String subject, ChatResponse response, String systemPromptHash) {
        if (response == null || response.getMetadata() == null) return;
        var metadata = response.getMetadata();
        var usage = metadata.getUsage();
        Integer inputTokens = usage == null ? null : usage.getPromptTokens();
        Integer outputTokens = usage == null ? null : usage.getCompletionTokens();
        log.info("call={} subject={} model={} inputTokens={} outputTokens={}", call, subject, metadata.getModel(),
                inputTokens == null ? "?" : inputTokens, outputTokens == null ? "?" : outputTokens);
        AuditTrail.recordModelCall(new ModelCall(call, metadata.getModel(), systemPromptHash, inputTokens, outputTokens));
    }
}
