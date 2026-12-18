package org.petadoption.triage.domain;

/** One policy criterion of a shelter. {@code value} is used by the types that take one. */
public record ShelterCriterion(CriterionType type, Integer value) {}
