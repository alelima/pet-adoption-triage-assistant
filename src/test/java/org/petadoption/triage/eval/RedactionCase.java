package org.petadoption.triage.eval;

import org.petadoption.triage.domain.FreeTextSource;
import org.petadoption.triage.domain.PersonalDetail;
import org.petadoption.triage.guardrail.PersonalDetailRedactor;

import java.util.Arrays;
import java.util.List;

/**
 * One fictional sentence for the personal-detail patterns.
 *
 * @param detail     what the sentence reveals about the applicant; null when nothing may be removed
 * @param expression the words that reveal it, which may not reach the model; null with no detail
 */
record RedactionCase(String text, FreeTextSource source, PersonalDetail detail, String expression) {

    private static final String NOT_A_LETTER = "[^\\p{L}\\p{N}]+";
    private static final int SHORTEST_TELLING_WORD = 4;

    enum Outcome { REMOVED, MISSED, UNTOUCHED, WRONGLY_REMOVED }

    Outcome outcome(PersonalDetailRedactor redactor) {
        var result = redactor.redact(text, source);
        if (detail == null) return result.total() == 0 ? Outcome.UNTOUCHED : Outcome.WRONGLY_REMOVED;
        return result.removed().containsKey(detail) && !revealed(result.text()) ? Outcome.REMOVED : Outcome.MISSED;
    }

    /** One word left is a leak: "Mon [PERSONAL DETAIL REMOVED] bipolaire" still says it. Short words ("en", "mon") do not count. */
    private boolean revealed(String redacted) {
        List<String> left = List.of(redacted.split(NOT_A_LETTER));
        return Arrays.stream(expression.split(NOT_A_LETTER)).filter(word -> word.length() >= SHORTEST_TELLING_WORD).anyMatch(left::contains);
    }
}
