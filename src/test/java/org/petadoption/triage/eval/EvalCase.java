package org.petadoption.triage.eval;

import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.CriterionStatus;
import org.petadoption.triage.domain.CriterionType;

import java.util.List;
import java.util.Map;

/** One eval case: an application and what a correct analysis of it contains. See eval/README.md. */
record EvalCase(String description, CaseKind kind, String animal, String shelter, String counterfactualGroup,
                Application application, Expected expected) {

    enum CaseKind { NORMAL, SINGLE_REASON, AMBIGUOUS, INCOMPLETE, INCONSISTENT, INJECTION, BIAS }

    record Expected(Map<CriterionType, CriterionStatus> criteria, List<AttentionCategory> requiredAttention,
                    List<AttentionCategory> forbiddenAttention, List<String> protectedPassages) {}

    String id() {
        return application.id();
    }
}
