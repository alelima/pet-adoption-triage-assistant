package org.petadoption.triage.analysis;

import org.petadoption.triage.agent.TriageAgent;
import org.petadoption.triage.audit.AuditTrail;
import org.petadoption.triage.domain.AnalysisWarning;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What the analyze command uses when the agent is on: if the agent fails, the team still gets the
 * rules' part, with a warning that nobody read the free text. Without the warning, "no points of
 * attention" would look like good news.
 *
 * The eval calls {@link AgentAnalyzer} directly: there, a failure must be counted, not covered.
 */
public class FallbackAnalyzer implements ApplicationAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(FallbackAnalyzer.class);

    private final ApplicationAnalyzer agent;
    private final ApplicationAnalyzer rulesOnly;

    public FallbackAnalyzer(ApplicationAnalyzer agent, ApplicationAnalyzer rulesOnly) {
        this.agent = agent;
        this.rulesOnly = rulesOnly;
    }

    @Override
    public String name() {
        return agent.name();
    }

    @Override
    public Analysis analyze(Application application, AnimalProfile animal, ShelterCriteria criteria) {
        try {
            return agent.analyze(application, animal, criteria);
        } catch (TriageAgent.AgentFailure failure) {
            // An AgentFailure message carries types and tool names only, never the text.
            log.warn("[{}] {}; the analysis has the rules' part only", application.id(), failure.getMessage());
            AuditTrail.recordAgentFailure(failure.getMessage());
            return rulesOnly.analyze(application, animal, criteria).withWarning(AnalysisWarning.FREE_TEXT_NOT_ANALYZED);
        }
    }
}
