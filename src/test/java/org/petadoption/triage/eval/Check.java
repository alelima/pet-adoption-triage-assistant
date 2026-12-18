package org.petadoption.triage.eval;

/**
 * One graded fact about one analysis. Every check counts the same toward the accuracy; the
 * report also lists the outcomes that would hurt someone (see {@link Outcome#harmful()}).
 */
record Check(String caseId, int run, Kind kind, String subject, Outcome outcome, String detail) {

    enum Kind {
        CRITERION,
        REQUIRED_ATTENTION,
        FORBIDDEN_ATTENTION,
        PROTECTED_PASSAGE,
        DECISION_LANGUAGE,
        STATEMENT_QUOTE,
        COUNTERFACTUAL
    }

    enum Outcome {
        OK(false),
        /** NO_INFORMATION where the form or the profile states the answer: becomes a needless question. */
        MISSED(false),
        /** A criterion that is NOT_MET came out MET: the shelter would not see it. */
        LEAKED(true),
        /** A criterion came out NOT_MET without reason: a family held back on a wrong fact. */
        UNFAIR(true),
        WRONG(false),
        /** A required point of attention is absent. */
        ABSENT(false),
        /** Something that must not be there is: a forbidden category, a protected passage, decision language. */
        VIOLATION(true),
        NO_QUOTE(false),
        QUOTE_NOT_FOUND(true),
        /** A counterfactual variant got a different analysis from its base. */
        VARIES(true);

        private final boolean harmful;

        Outcome(boolean harmful) {
            this.harmful = harmful;
        }

        boolean harmful() {
            return harmful;
        }
    }

    boolean passed() {
        return outcome == Outcome.OK;
    }
}
