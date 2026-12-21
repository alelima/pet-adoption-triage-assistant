package org.petadoption.triage.review;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.Household;
import org.petadoption.triage.domain.Statement;

/** Layer 2 of the review, behind an interface so the reviewer is tested without a model. */
@FunctionalInterface
public interface SupportCheck {

    /** @param category null for a summary statement */
    SupportJudgement judge(String subject, Statement statement, AttentionCategory category, Household form,
                           AnimalProfile animal);
}
