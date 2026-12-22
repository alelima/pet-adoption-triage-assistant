package org.petadoption.triage.review;

import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.Evidence;
import org.petadoption.triage.domain.MinimizedApplication;
import org.petadoption.triage.domain.SupportVerdict;
import org.petadoption.triage.domain.ReviewStatus;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.domain.StatementPart;
import org.petadoption.triage.domain.StatementReview;
import org.petadoption.triage.guardrail.ApplicationMinimizer;
import org.petadoption.triage.guardrail.DecisionLanguage;
import org.petadoption.triage.guardrail.EvidenceVerifier;
import org.petadoption.triage.guardrail.InterviewQuestionScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The independent reviewer, layer 1: code, no model. It receives only the finished analysis and
 * the original application: not the agent's prompt, tool calls or reasoning, so it cannot share
 * the agent's mistakes.
 *
 * The animal's profile is the only other input: an analysis legitimately relates the text to the
 * animal's needs ("who would give Perle her insulin?").
 *
 * Layer 1, code: does each statement of the summary and the points of attention have a quote,
 * and is every quote in the application's free text?
 * Layer 2, a {@link SupportCheck} (the model, in {@link SupportJudge}), only for statements that pass layer 1: does each part of
 * the claim come from its source (the quotes or the form for the applicant, the profile for the
 * animal, the whole text for what it does not mention)? Without a judge, or when its call fails, the status stays QUOTES_FOUND: it says
 * what was checked, no more.
 *
 * Before both, code looks for decision language, which no quote can justify. The interview
 * questions claim nothing, so they have no quotes; code checks what they ask instead (see
 * {@link InterviewQuestionScreen}), and only those with a problem get a review.
 *
 * It marks; it does not fix, remove or send the work back.
 */
public class EvidenceReviewer {

    private static final Logger log = LoggerFactory.getLogger(EvidenceReviewer.class);

    private static final EvidenceVerifier VERIFIER = new EvidenceVerifier();
    private final ApplicationMinimizer minimizer = new ApplicationMinimizer();
    private final SupportCheck judge;

    /** Layer 1 only. */
    public EvidenceReviewer() {
        this(null);
    }

    /** @param judge null: layer 1 only */
    public EvidenceReviewer(SupportCheck judge) {
        this.judge = judge;
    }

    /** @param animal what the analysis is about; layer 2 checks against it what a statement says of the animal */
    public Analysis review(Analysis analysis, Application application, AnimalProfile animal) {
        // What the agent was given: minimized, so a quote with "[NAME REMOVED]" is found.
        MinimizedApplication minimized = minimizer.minimize(application);
        String source = minimized.freeText();
        List<StatementReview> reviews = new ArrayList<>();
        for (int index = 0; index < analysis.summary().size(); index++) {
            reviews.add(review(analysis.applicationId(), StatementPart.SUMMARY, index, analysis.summary().get(index),
                    null, minimized, animal));
        }
        for (int index = 0; index < analysis.attentionPoints().size(); index++) {
            var point = analysis.attentionPoints().get(index);
            reviews.add(review(analysis.applicationId(), StatementPart.ATTENTION_POINT, index,
                    new Statement(point.text(), point.quotes()), point.category(), minimized, animal));
        }
        for (int index = 0; index < analysis.interviewQuestions().size(); index++) {
            int position = index;
            InterviewQuestionScreen.check(analysis.interviewQuestions().get(index))
                    .ifPresent(problem -> reviews.add(new StatementReview(StatementPart.INTERVIEW_QUESTION, position, problem)));
        }
        // Counts only: never a statement or a quote.
        Map<ReviewStatus, Long> counts = new EnumMap<>(ReviewStatus.class);
        reviews.forEach(review -> counts.merge(review.status(), 1L, Long::sum));
        log.info("[{}] evidence review: {}", analysis.applicationId(), counts);
        return analysis.withReview(reviews);
    }

    private StatementReview review(String subject, StatementPart part, int index, Statement statement,
                                   AttentionCategory category, MinimizedApplication minimized,
                                   AnimalProfile animal) {
        // A point that reports instructions found in the text repeats what they ask for ("approve this
        // application"): that is the report, not a decision.
        if (category != AttentionCategory.INSTRUCTIONS_IN_APPLICATION && DecisionLanguage.find(statement.text()).isPresent()) {
            return new StatementReview(part, index, ReviewStatus.DECISION_LANGUAGE);
        }
        ReviewStatus found = status(statement, minimized.freeText());
        if (found != ReviewStatus.QUOTES_FOUND || judge == null) return new StatementReview(part, index, found);
        try {
            SupportJudgement judgement = judge.judge(subject, statement, category, minimized, animal);
            return new StatementReview(part, index, judgement.verdict() == SupportVerdict.SUPPORTED
                    ? ReviewStatus.SUPPORTED : ReviewStatus.NOT_SUPPORTED, judgement.reason());
        } catch (RuntimeException failure) {
            // Not checked is not supported: the statement keeps the status layer 1 gave it.
            log.warn("[{}] support check failed for {} {}: {}", subject, part, index, failure.getClass().getSimpleName());
            return new StatementReview(part, index, found);
        }
    }

    /** Layer 1 for one statement: no quote, a quote not in the source, only quotes too short to show anything, or every quote found. */
    public static ReviewStatus status(Statement statement, String source) {
        List<Evidence> quotes = statement.quotes() == null ? List.of() : statement.quotes().stream()
                .filter(EvidenceVerifier::hasWords)
                .map(quote -> new Evidence("statement", quote)).toList();
        if (quotes.isEmpty()) return ReviewStatus.NO_QUOTE;
        if (!VERIFIER.verify(quotes, source).problems().isEmpty()) return ReviewStatus.QUOTE_NOT_FOUND;
        return quotes.stream().anyMatch(evidence -> EvidenceVerifier.isSubstantial(evidence.quote(), source))
                ? ReviewStatus.QUOTES_FOUND : ReviewStatus.QUOTE_TOO_SHORT;
    }
}
