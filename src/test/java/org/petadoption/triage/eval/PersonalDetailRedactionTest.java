package org.petadoption.triage.eval;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.eval.RedactionCase.Outcome;
import org.petadoption.triage.guardrail.PersonalDetailRedactor;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two sets, two questions. The development sentences are the ones the patterns were written against,
 * so every one must pass and that proves little. The held-out ones were measured only after the
 * patterns were frozen: their rate is the honest one. See eval/README.md before touching either.
 */
class PersonalDetailRedactionTest {

    private static final Path SENTENCES = Path.of("src/test/resources/eval/redaction");

    /** What the patterns removed when they were frozen, of 61. It may only go up, and not by tuning to these sentences. */
    private static final int HELD_OUT_REMOVED = 38;

    private final PersonalDetailRedactor redactor = new PersonalDetailRedactor();

    @Test
    void everyDevelopmentSentenceIsHandled() {
        assertThat(sentences("development.json"))
                .filteredOn(sentence -> List.of(Outcome.MISSED, Outcome.WRONGLY_REMOVED).contains(sentence.outcome(redactor)))
                .isEmpty();
    }

    @Test
    void heldOutSentencesDoNotGetWorse() {
        List<RedactionCase> revealing = sentences("held-out.json").stream().filter(sentence -> sentence.detail() != null).toList();
        assertThat(revealing).filteredOn(sentence -> sentence.outcome(redactor) == Outcome.REMOVED)
                .hasSizeGreaterThanOrEqualTo(HELD_OUT_REMOVED);
    }

    /** A pattern that erases facts about the animal or the home costs the shelter information. */
    @Test
    void heldOutOrdinarySentencesAreUntouched() {
        assertThat(sentences("held-out.json")).filteredOn(sentence -> sentence.detail() == null).isNotEmpty()
                .allMatch(sentence -> sentence.outcome(redactor) == Outcome.UNTOUCHED);
    }

    private static List<RedactionCase> sentences(String file) {
        return Arrays.asList(JsonMapper.builder().build().readValue(SENTENCES.resolve(file).toFile(), RedactionCase[].class));
    }
}
