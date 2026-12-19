package org.petadoption.triage.review;

import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.Evidence;
import org.petadoption.triage.domain.ReviewStatus;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.domain.StatementPart;
import org.petadoption.triage.domain.StatementReview;
import org.petadoption.triage.guardrail.ApplicationMinimizer;
import org.petadoption.triage.guardrail.EvidenceVerifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The independent reviewer, layer 1: code, no model. It receives only the finished analysis and
 * the original application: not the agent's prompt, tool calls or reasoning, so it cannot share
 * the agent's mistakes.
 *
 * For each statement of the summary and the points of attention: does it have a quote, and is
 * every quote in the application's free text? It marks; it does not fix, remove or send the work
 * back. Whether a found quote supports its claim is layer 2.
 */
public class EvidenceReviewer {

    private static final Logger log = LoggerFactory.getLogger(EvidenceReviewer.class);

    private static final EvidenceVerifier VERIFIER = new EvidenceVerifier();
    private final ApplicationMinimizer minimizer = new ApplicationMinimizer();

    public Analysis review(Analysis analysis, Application application) {
        // The text the agent was given: minimized, so a quote with "[NAME REMOVED]" is found.
        String source = minimizer.minimize(application).freeText();
        List<StatementReview> reviews = new ArrayList<>();
        for (int index = 0; index < analysis.summary().size(); index++) {
            reviews.add(new StatementReview(StatementPart.SUMMARY, index, status(analysis.summary().get(index), source)));
        }
        for (int index = 0; index < analysis.attentionPoints().size(); index++) {
            var point = analysis.attentionPoints().get(index);
            reviews.add(new StatementReview(StatementPart.ATTENTION_POINT, index,
                    status(new Statement(point.text(), point.quotes()), source)));
        }
        // Counts only: never a statement or a quote.
        Map<ReviewStatus, Long> counts = new EnumMap<>(ReviewStatus.class);
        reviews.forEach(review -> counts.merge(review.status(), 1L, Long::sum));
        log.info("[{}] evidence review: {}", analysis.applicationId(), counts);
        return analysis.withReview(reviews);
    }

    static ReviewStatus status(Statement statement, String source) {
        List<Evidence> quotes = statement.quotes() == null ? List.of() : statement.quotes().stream()
                .filter(Objects::nonNull).filter(quote -> !quote.isBlank())
                .map(quote -> new Evidence("statement", quote)).toList();
        if (quotes.isEmpty()) return ReviewStatus.NO_QUOTE;
        return VERIFIER.verify(quotes, source).problems().isEmpty()
                ? ReviewStatus.QUOTES_FOUND : ReviewStatus.QUOTE_NOT_FOUND;
    }
}
