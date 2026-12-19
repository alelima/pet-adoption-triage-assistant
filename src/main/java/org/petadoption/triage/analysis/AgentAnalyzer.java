package org.petadoption.triage.analysis;

import org.petadoption.triage.agent.TriageAgent;
import org.petadoption.triage.domain.AgentFindings;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.rules.CriteriaEvaluator;
import org.petadoption.triage.rules.InterviewQuestions;
import org.petadoption.triage.tools.AnalysisInputs;

import java.util.List;
import java.util.stream.Stream;

/**
 * The rules, then the agent on the free text. The criteria come from the rules only; the agent
 * adds the summary, the points of attention and its questions after the rules' questions.
 */
public class AgentAnalyzer implements ApplicationAnalyzer {

    public static final String NAME = "agent";

    private final CriteriaEvaluator evaluator;
    private final InterviewQuestions questions;
    private final TriageAgent agent;

    public AgentAnalyzer(CriteriaEvaluator evaluator, InterviewQuestions questions, TriageAgent agent) {
        this.evaluator = evaluator;
        this.questions = questions;
        this.agent = agent;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Analysis analyze(Application application, AnimalProfile animal, ShelterCriteria criteria) {
        var results = evaluator.evaluate(application, animal, criteria);
        AgentFindings findings = agent.read(new AnalysisInputs(application, animal, criteria));
        List<String> allQuestions = Stream.concat(questions.forGaps(results, animal).stream(),
                findings.interviewQuestions().stream()).distinct().toList();
        return new Analysis(application.id(), animal.id(), findings.summary(), results, findings.attentionPoints(),
                allQuestions, name());
    }
}
