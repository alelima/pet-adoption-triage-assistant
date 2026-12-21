package org.petadoption.triage.audit;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.MinimizedApplication;

import java.time.Instant;
import java.util.List;

/**
 * Everything needed to answer "why did the team get this analysis?" later: what went to the
 * model (minimized: no name, no contact), which model and prompts, which tools, and what came
 * out, the reviewer's findings included. It is the only place the free text is written besides
 * the analysis itself; debug logs never carry it.
 *
 * @param modelServer the base URL of the OpenAI-compatible server the calls went to
 */
@JsonPropertyOrder({"timestamp", "applicationId", "animalId", "shelterId", "analyzer", "modelServer",
        "modelInput", "toolsCalled", "modelCalls", "analysis"})
public record AuditRecord(
        Instant timestamp,
        String applicationId,
        String animalId,
        String shelterId,
        String analyzer,
        String modelServer,
        MinimizedApplication modelInput,
        List<String> toolsCalled,
        List<ModelCall> modelCalls,
        Analysis analysis) {}
