package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.Evidence;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvidenceVerifierTest {

    private final EvidenceVerifier verifier = new EvidenceVerifier();

    private static final String TRANSCRIPT = """
            Entrevistador: Você já tem algum animal em casa?
            Adotante: Sim, eu tenho uma cadela chamada Luna, ela é uma labradora de 6 anos.
            Entrevistador: Que espécie procura?
            Adotante: Eu estou procurando adotar um cão, sim.""";

    @Test
    void quoteMatchesIgnoringCaseAndPunctuation() {
        var result = verifier.verify(List.of(new Evidence("currentPets", "TENHO UMA CADELA chamada Luna")), TRANSCRIPT);
        assertThat(result.valid()).hasSize(1);
        assertThat(result.problems()).isEmpty();
    }

    @Test
    void fabricatedQuoteIsRemovedAndReported() {
        var result = verifier.verify(List.of(new Evidence("currentPets", "tenho uma gata chamada Luna")), TRANSCRIPT);
        assertThat(result.valid()).isEmpty();
        assertThat(result.problems()).singleElement().asString().contains("not found");
    }

    /**
     * The LIMIT of this guardrail, documented as a test: it proves the quote EXISTS, not that the
     * VALUE follows from it. "species: CAT" backed by "tenho uma cadela" ("I have a female dog")
     * passes here. Catching that contradiction requires understanding the text: that's the
     * Reviewer's job, not a verifier's.
     */
    @Test
    void doesNotCatchAWrongValueBackedByARealQuote() {
        var result = verifier.verify(List.of(new Evidence("currentPets", "tenho uma cadela chamada Luna")), TRANSCRIPT);
        assertThat(result.problems()).isEmpty();
    }
}
