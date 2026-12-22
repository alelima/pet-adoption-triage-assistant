package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.Evidence;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * OUTPUT guardrail, shared by both extractors (profile text → animal, transcript → adopter).
 *
 * Every quote must appear verbatim in the source. An invented quote is a sign of
 * hallucination: it is removed and reported. Which fields NEED a quote is a question about the
 * profile, not the source: EvidenceCoherence answers it.
 *
 * We don't fix the profile silently: we return what we found, and the caller decides
 * (warn, ask for human confirmation, have the Reviewer look at it).
 */
public final class EvidenceVerifier {

    /** "il a un" has three words and says nothing, hence the length too. */
    private static final int MINIMUM_WORDS = 3;
    private static final int MINIMUM_LENGTH = 10;

    public record Result(List<Evidence> valid, List<String> problems) {}

    public Result verify(List<Evidence> evidence, String source) {
        List<String> problems = new ArrayList<>();
        String haystack = normalize(source);
        List<Evidence> valid = evidence == null ? List.of() : evidence.stream()
                .filter(item -> {
                    boolean found = hasWords(item.quote()) && containsWords(haystack, normalize(item.quote()));
                    // The field only, never the quote: problems are logged, and a quote of an
                    // application is personal data.
                    if (!found) problems.add("quote not found in the source (field %s)".formatted(item.field()));
                    return found;
                })
                .toList();
        return new Result(valid, problems);
    }

    /** "..." has no words: normalized, it is empty, and an empty text is "contained" in every source. */
    public static boolean hasWords(String quote) {
        return quote != null && !normalize(quote).isEmpty();
    }

    /** Whole words only: "ans" is not a quote of "dans". Both texts are normalized. */
    private static boolean containsWords(String haystack, String quote) {
        return (" " + haystack + " ").contains(" " + quote + " ");
    }

    /**
     * Whether a quote is long enough to show something: a few words, or a whole sentence of the
     * source, however short (interview notes: "Locataire. Deux chats.").
     */
    public static boolean isSubstantial(String quote, String source) {
        String normalized = normalize(quote);
        if (normalized.split(" ").length >= MINIMUM_WORDS && normalized.length() >= MINIMUM_LENGTH) return true;
        return Arrays.stream(source.split("[.!?;\\n]+")).anyMatch(sentence -> hasWords(sentence) && normalize(sentence).equals(normalized));
    }

    /** Ignores case, punctuation and whitespace: "SANS CHIEN." matches "sans chien". */
    static String normalize(String text) {
        return text.toLowerCase().replaceAll("[\\s\\p{Punct}’«»]+", " ").trim();
    }
}
