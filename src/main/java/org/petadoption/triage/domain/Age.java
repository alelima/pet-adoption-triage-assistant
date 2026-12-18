package org.petadoption.triage.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.petadoption.triage.domain.Enums.AgeStatus;

/**
 * The animal's age as stated in its profile, in months (so "4 mois" fits as well as "7 ans").
 *
 * Same idea as {@link Limit}: the schema can require an integer without forcing the model to
 * invent one, because "not stated" lives in the enum. The LLM only reads the number off the
 * text; turning it into an {@link Enums.AgeGroup} is a rule, so code does it.
 */
public record Age(AgeStatus status, int months) {

    public static final Age UNKNOWN = new Age(AgeStatus.UNKNOWN, 0);

    public static Age ofMonths(int months) {
        return new Age(AgeStatus.KNOWN, months);
    }

    public static Age ofYears(int years) {
        return ofMonths(years * 12);
    }

    @JsonIgnore   // same reason as Limit.isLimited(): keep it out of the JSON contract
    public boolean isKnown() {
        return status == AgeStatus.KNOWN;
    }
}
