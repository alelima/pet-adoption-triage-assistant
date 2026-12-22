package org.petadoption.triage.audit;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Collects what happened during one analysis (model calls, tools called) for the audit record.
 *
 * It is bound to the thread, like a logging context, so the agent and the reviewer record their
 * calls without the audit being threaded through every signature. An analysis runs on one
 * thread; outside an open trail, recording does nothing.
 */
public final class AuditTrail implements AutoCloseable {

    private static final ThreadLocal<AuditTrail> CURRENT = new ThreadLocal<>();

    private final List<ModelCall> modelCalls = new ArrayList<>();
    private final Set<String> toolsCalled = new LinkedHashSet<>();
    private String agentFailure;

    private AuditTrail() {}

    public static AuditTrail open() {
        if (CURRENT.get() != null) throw new IllegalStateException("An audit trail is already open on this thread");
        AuditTrail trail = new AuditTrail();
        CURRENT.set(trail);
        return trail;
    }

    public static void recordModelCall(ModelCall call) {
        AuditTrail trail = CURRENT.get();
        if (trail != null) trail.modelCalls.add(call);
    }

    public static void recordToolCall(String toolName) {
        AuditTrail trail = CURRENT.get();
        if (trail != null) trail.toolsCalled.add(toolName);
    }

    /** @param reason types and names only, never the application's text */
    public static void recordAgentFailure(String reason) {
        AuditTrail trail = CURRENT.get();
        if (trail != null) trail.agentFailure = reason;
    }

    /** Why the agent failed; null when it did not. */
    public String agentFailure() {
        return agentFailure;
    }

    public List<ModelCall> modelCalls() {
        return List.copyOf(modelCalls);
    }

    public List<String> toolsCalled() {
        return List.copyOf(toolsCalled);
    }

    @Override
    public void close() {
        CURRENT.remove();
    }
}
