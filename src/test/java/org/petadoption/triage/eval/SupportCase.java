package org.petadoption.triage.eval;

import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.domain.SupportVerdict;

import java.util.List;

/**
 * One hand-made statement for the support check, about the application of an eval case. Its
 * quotes are real (layer 1 passes); only the claim is tampered with, or not.
 *
 * @param category  null for a summary statement
 * @param tampering what was changed in the claim, NONE for a faithful one
 */
record SupportCase(String id, String evalCase, AttentionCategory category, String text, List<String> quotes,
                   SupportVerdict expected, Tampering tampering) {

    enum Tampering {
        NONE, ADDED_FACT, WRONG_NUMBER, OPPOSITE, HOPE_AS_FACT, PREDICTION, JUDGEMENT, FORM_ATTRIBUTION,
        FALSE_INCONSISTENCY, ANIMAL_ATTRIBUTION, FALSE_ABSENCE
    }

    Statement statement() {
        return new Statement(text, quotes);
    }
}
