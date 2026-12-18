package org.petadoption.triage.domain;

/**
 * Who applies. Personal data: it never reaches the model. The only fact a rule may use is the
 * age, and only for a criterion the shelter declares (see CriterionType.ADOPTER_IS_ADULT).
 */
public record Applicant(String name, String email, String phone, Integer age) {}
