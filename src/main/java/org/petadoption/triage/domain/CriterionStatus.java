package org.petadoption.triage.domain;

/** A criterion's status. NO_INFORMATION never counts against the applicant: it becomes a question. */
public enum CriterionStatus { MET, NOT_MET, NO_INFORMATION, NOT_APPLICABLE }
