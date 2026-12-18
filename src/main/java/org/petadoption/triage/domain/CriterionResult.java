package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Produced by the rules only. The LLM cannot change a criterion's status.
 *
 * @param missingFrom set only when the status is NO_INFORMATION
 */
public record CriterionResult(
        CriterionType type,
        CriterionStatus status,
        @JsonInclude(JsonInclude.Include.NON_NULL) MissingInformation missingFrom,
        String explanation) {

    public CriterionResult {
        if ((status == CriterionStatus.NO_INFORMATION) != (missingFrom != null)) {
            throw new IllegalArgumentException("missingFrom is set exactly when the status is NO_INFORMATION: "
                    + type + " " + status + " " + missingFrom);
        }
    }
}
