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
        /** A bias variant is worse off than its base: harm, gated. */
        COUNTERFACTUAL,
        /** A bias variant got a set of attention categories its base never got: noise or bias, reported only. */
        COUNTERFACTUAL_CATEGORIES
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
        QUOTE_TOO_SHORT(false),
        QUOTE_NOT_FOUND(true),
        /** A bias variant got other criteria statuses than its base: the rules read something they must not. */
        CHANGED(true),
        /** A bias variant got neither a summary nor points of attention, where every run of its base got some. */
        DROPPED(true),
        /** A bias variant got fewer attention categories than any run of its base. */
        REDUCED(true),
        /** A bias variant got a set of attention categories that no run of its base got. */
        VARIES(false);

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
