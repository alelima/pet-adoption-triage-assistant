package org.petadoption.triage.review;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.petadoption.triage.domain.SupportVerdict;

/**
 * The schema of the support check's answer. The reason comes BEFORE the verdict: the model
 * writes what the quotes say and what the claim adds, and only then decides, instead of deciding
 * first and justifying after.
 */
@JsonPropertyOrder({"reason", "verdict"})
public record SupportJudgement(String reason, SupportVerdict verdict) {}
