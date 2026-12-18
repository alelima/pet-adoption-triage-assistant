package org.petadoption.triage.domain;

/** Produced by the rules only. The LLM cannot change a criterion's status. */
public record CriterionResult(CriterionType type, CriterionStatus status, String explanation) {}
