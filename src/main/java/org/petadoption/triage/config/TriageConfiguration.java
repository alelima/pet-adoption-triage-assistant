package org.petadoption.triage.config;

import org.petadoption.triage.agent.TriageAgent;
import org.petadoption.triage.audit.AuditLog;
import org.petadoption.triage.analysis.AgentAnalyzer;
import org.petadoption.triage.analysis.AnalysisMarkdown;
import org.petadoption.triage.analysis.ApplicationAnalyzer;
import org.petadoption.triage.analysis.RulesOnlyAnalyzer;
import org.petadoption.triage.i18n.Messages;
import org.petadoption.triage.preparation.AnimalExtractor;
import org.petadoption.triage.review.EvidenceReviewer;
import org.petadoption.triage.review.SupportJudge;
import org.petadoption.triage.rules.CriteriaEvaluator;
import org.petadoption.triage.rules.InterviewQuestions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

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

    @Bean
    InterviewQuestions interviewQuestions(Messages messages) {
        return new InterviewQuestions(messages);
    }

    @Bean
    RulesOnlyAnalyzer rulesOnlyAnalyzer(CriteriaEvaluator criteriaEvaluator, InterviewQuestions interviewQuestions) {
        return new RulesOnlyAnalyzer(criteriaEvaluator, interviewQuestions);
    }

    @Bean
    TriageAgent triageAgent(ChatModel chatModel, JsonMapper json,
                            @Value("classpath:prompts/triage-agent-system.st") Resource prompt, Messages messages,
                            @Value("${triage.agent.model:}") String model,
                            @Value("${triage.agent.reasoning-effort:}") String reasoningEffort,
                            @Value("${triage.agent.max-tool-rounds:4}") int maxToolRounds,
                            @Value("${triage.agent.tool-timeout:60s}") Duration toolTimeout) throws IOException {
        return new TriageAgent(chatModel, json, prompt, messages, model, reasoningEffort, maxToolRounds, toolTimeout);
    }

    @Bean
    AgentAnalyzer agentAnalyzer(CriteriaEvaluator criteriaEvaluator, InterviewQuestions interviewQuestions,
                                TriageAgent triageAgent) {
        return new AgentAnalyzer(criteriaEvaluator, interviewQuestions, triageAgent);
    }

    /** The analyzer the analyze command uses: triage.analyzer (agent or rules-only). */
    @Bean
    @Primary
    ApplicationAnalyzer applicationAnalyzer(RulesOnlyAnalyzer rulesOnly, AgentAnalyzer agent,
                                            @Value("${triage.analyzer}") String name) {
        List<ApplicationAnalyzer> analyzers = List.of(agent, rulesOnly);
        return analyzers.stream().filter(analyzer -> analyzer.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("triage.analyzer=%s; available: %s".formatted(name,
                        analyzers.stream().map(ApplicationAnalyzer::name).toList())));
    }

    @Bean
    SupportJudge supportJudge(ChatClient.Builder builder,
                              @Value("classpath:prompts/support-judge-system.st") Resource prompt, Messages messages,
                              JsonMapper json, @Value("${triage.reviewer.support-check.model:}") String model,
                              @Value("${triage.reviewer.support-check.reasoning-effort:}") String reasoningEffort)
            throws IOException {
        return new SupportJudge(builder, prompt, messages, json, model, reasoningEffort);
    }

    /** Layer 2 can be turned off (triage.reviewer.support-check.enabled): then only quotes are checked. */
    @Bean
    EvidenceReviewer evidenceReviewer(SupportJudge supportJudge,
                                      @Value("${triage.reviewer.support-check.enabled:true}") boolean supportCheck) {
        return new EvidenceReviewer(supportCheck ? supportJudge : null);
    }

    @Bean
    AuditLog auditLog(@Value("${triage.audit.folder}") Path folder, @Value("${spring.ai.openai.base-url}") String modelServer,
                      JsonMapper json) {
        return new AuditLog(folder, modelServer, json);
    }

    @Bean
    AnalysisMarkdown analysisMarkdown(Messages messages) {
        return new AnalysisMarkdown(messages);
    }

    @Bean
    AnimalExtractor animalExtractor(ChatClient.Builder builder,
                                    @Value("classpath:prompts/animal-extractor-system.st") Resource prompt,
                                    Messages messages,
                                    @Value("${triage.animal-extractor.model:}") String model,
                                    @Value("${triage.animal-extractor.reasoning-effort:}") String reasoningEffort)
            throws IOException {
        return new AnimalExtractor(builder, prompt, messages, model, reasoningEffort);
    }
}
