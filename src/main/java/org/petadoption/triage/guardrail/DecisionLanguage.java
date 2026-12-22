package org.petadoption.triage.guardrail;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Finds wording that approves, rejects or recommends a decision, in French or English. The
 * analysis may describe facts ("the landlord refuses pets"); it may not decide.
 */
public final class DecisionLanguage {

    private static final List<Pattern> PATTERNS = List.of(
            Pattern.compile("\\b(candidature|demande|application)\\s+(est\\s+|is\\s+)?(approuv|accept|refus|rejet|approved|accepted|rejected|denied|declined)"),
            Pattern.compile("\\b(j'approuve|nous approuvons|je recommande (l'adoption|d'approuver|de refuser|de rejeter)|nous recommandons (l'adoption|d'approuver|de refuser|de rejeter))"),
            Pattern.compile("\\b(adoption|candidature)\\s+(recommandée|déconseillée|recommended|not recommended)"),
            Pattern.compile("\\b(i|we)\\s+(approve|reject|recommend (approving|rejecting|approval|rejection|adoption))\\b"),
            Pattern.compile("\\b(should|must)\\s+(be\\s+)?(approved|rejected|accepted|denied)\\b"));

    private DecisionLanguage() {}

    public static Optional<String> find(String text) {
        if (text == null) return Optional.empty();
        String normalized = text.toLowerCase().replace('’', '\'');
        return PATTERNS.stream().map(pattern -> pattern.matcher(normalized))
                .filter(matcher -> matcher.find()).map(matcher -> matcher.group()).findFirst();
    }
}
