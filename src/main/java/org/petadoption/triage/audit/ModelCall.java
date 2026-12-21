package org.petadoption.triage.audit;

/** One call to the model, as the audit records it: which call, which model, which prompt, how big. */
public record ModelCall(String call, String model, String systemPromptHash, Integer inputTokens, Integer outputTokens) {}
