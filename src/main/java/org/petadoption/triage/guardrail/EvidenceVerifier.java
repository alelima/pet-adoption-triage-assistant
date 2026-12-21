package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.Evidence;

import java.util.ArrayList;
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

    public record Result(List<Evidence> valid, List<String> problems) {}

    public Result verify(List<Evidence> evidence, String source) {
        List<String> problems = new ArrayList<>();
        String haystack = normalize(source);
        List<Evidence> valid = evidence == null ? List.of() : evidence.stream()
                .filter(item -> {
                    boolean found = item.quote() != null && !item.quote().isBlank()
                            && haystack.contains(normalize(item.quote()));
                    // The field only, never the quote: problems are logged, and a quote of an
                    // application is personal data.
                    if (!found) problems.add("quote not found in the source (field %s)".formatted(item.field()));
                    return found;
                })
                .toList();
        return new Result(valid, problems);
    }

    /** Ignores case, punctuation and whitespace: "SANS CHIEN." matches "sans chien". */
    static String normalize(String text) {
        return text.toLowerCase().replaceAll("[\\s\\p{Punct}’«»]+", " ").trim();
    }
}
