package org.petadoption.triage.analysis;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.rules.CriteriaEvaluator;

import java.util.List;

/**
 * The criteria from the rules, and nothing else: no summary, no points of attention, no
 * questions. It reads only the form, never the free text, so it is what the system can say
 * without a model. The agent (step 3) adds the reading of the letter and the notes on top.
 */
public class RulesOnlyAnalyzer implements ApplicationAnalyzer {

    public static final String NAME = "rules-only";

    private final CriteriaEvaluator evaluator;

    public RulesOnlyAnalyzer(CriteriaEvaluator evaluator) {
        this.evaluator = evaluator;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Analysis analyze(Application application, AnimalProfile animal, ShelterCriteria criteria) {
        return new Analysis(application.id(), animal.id(), List.of(),
                evaluator.evaluate(application, animal, criteria), List.of(), List.of(), name());
    }
}
