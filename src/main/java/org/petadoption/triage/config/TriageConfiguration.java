package org.petadoption.triage.config;

import org.petadoption.triage.analysis.AnalysisMarkdown;
import org.petadoption.triage.analysis.ApplicationAnalyzer;
import org.petadoption.triage.analysis.RulesOnlyAnalyzer;
import org.petadoption.triage.i18n.Messages;
import org.petadoption.triage.rules.CriteriaEvaluator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wiring only. The classes it creates are plain Java and know nothing about Spring, so the
 * tests and the eval build them directly.
 */
@Configuration
public class TriageConfiguration {

    @Bean
    Messages messages(@Value("${triage.output-locale}") String outputLocale) {
        return Messages.forTag(outputLocale);
    }

    @Bean
    CriteriaEvaluator criteriaEvaluator(Messages messages) {
        return new CriteriaEvaluator(messages);
    }

    /** Rules only, for now. Step 3 replaces it with the agent, which uses the same rules. */
    @Bean
    ApplicationAnalyzer applicationAnalyzer(CriteriaEvaluator criteriaEvaluator) {
        return new RulesOnlyAnalyzer(criteriaEvaluator);
    }

    @Bean
    AnalysisMarkdown analysisMarkdown(Messages messages) {
        return new AnalysisMarkdown(messages);
    }
}
