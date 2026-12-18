package org.petadoption.triage.preparation;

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
        if (response == null || response.getMetadata() == null) return;
        var metadata = response.getMetadata();
        var usage = metadata.getUsage();
        log.info("call={} subject={} model={} inputTokens={} outputTokens={}", call, subject, metadata.getModel(),
                usage == null ? "?" : usage.getPromptTokens(), usage == null ? "?" : usage.getCompletionTokens());
    }
}
