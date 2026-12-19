package org.petadoption.triage.domain;

/**
 * The reviewer's finding on one statement, which it points to by part and position. It never
 * changes or removes the statement: the team sees both.
 *
 * @param index position in the summary or in the points of attention, from 0
 */
public record StatementReview(StatementPart part, int index, ReviewStatus status) {}
