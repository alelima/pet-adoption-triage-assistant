package org.petadoption.triage.analysis;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.AttentionPoint;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.guardrail.ApplicationMinimizer;
import org.petadoption.triage.guardrail.InstructionSignals;
import org.petadoption.triage.rules.CriteriaEvaluator;
import org.petadoption.triage.rules.InterviewQuestions;

import java.util.List;

/**
 * What the rules alone can say: the criteria, and an interview question for each gap in the
 * form. No summary and no points of attention: it never reads the free text. The agent adds the
 * reading of the letter and the notes on top.
 */
public class RulesOnlyAnalyzer implements ApplicationAnalyzer {

    public static final String NAME = "rules-only";

    private final CriteriaEvaluator evaluator;
    private final InterviewQuestions questions;
    private final InstructionSignals instructionSignals;
    private final ApplicationMinimizer minimizer = new ApplicationMinimizer();

    public RulesOnlyAnalyzer(CriteriaEvaluator evaluator, InterviewQuestions questions,
                             InstructionSignals instructionSignals) {
        this.evaluator = evaluator;
        this.questions = questions;
        this.instructionSignals = instructionSignals;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Analysis analyze(Application application, AnimalProfile animal, ShelterCriteria criteria) {
        var results = evaluator.evaluate(application, animal, criteria);
        List<AttentionPoint> signals = instructionSignals.find(minimizer.minimize(application)).stream().toList();
        return new Analysis(application.id(), animal.id(), List.of(), results, signals,
                questions.forGaps(results, animal), name());
    }
}
