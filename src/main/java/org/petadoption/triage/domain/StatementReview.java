package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The reviewer's finding on one statement, which it points to by part and position. It never
 * changes or removes the statement: the team sees both.
 *
 * @param index  position in the summary, the points of attention or the questions, from 0
 * @param reason why the quotes do or do not support the claim, when layer 2 ran
 */
public record StatementReview(StatementPart part, int index, ReviewStatus status,
                              @JsonInclude(JsonInclude.Include.NON_NULL) String reason) {

    public StatementReview(StatementPart part, int index, ReviewStatus status) {
        this(part, index, status, null);
    }
}
