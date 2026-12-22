package org.petadoption.triage.audit;

import org.petadoption.triage.domain.PersonalDetail;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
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
 * @param personalDetailsRemoved how many details about the person minimization replaced, by kind; the
 *                               replaced text itself is in the application, never here
 * @param agentFailure why the agent produced nothing, when it failed; the analysis then has the rules' part only
 */
@JsonPropertyOrder({"timestamp", "applicationId", "animalId", "shelterId", "analyzer", "modelServer",
        "modelInput", "personalDetailsRemoved", "toolsCalled", "modelCalls", "agentFailure", "analysis"})
public record AuditRecord(
        Instant timestamp,
        String applicationId,
        String animalId,
        String shelterId,
        String analyzer,
        String modelServer,
        MinimizedApplication modelInput,
        Map<PersonalDetail, Integer> personalDetailsRemoved,
        List<String> toolsCalled,
        List<ModelCall> modelCalls,
        @JsonInclude(JsonInclude.Include.NON_NULL) String agentFailure,
        Analysis analysis) {}
