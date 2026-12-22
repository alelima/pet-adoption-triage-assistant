package org.petadoption.triage.review;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.MinimizedApplication;
import org.petadoption.triage.domain.Statement;

/** Layer 2 of the review, behind an interface so the reviewer is tested without a model. */
@FunctionalInterface
public interface SupportCheck {

    /**
     * @param category    null for a summary statement
     * @param application what the agent was given: the same minimized text, never the original
     */
    SupportJudgement judge(String subject, Statement statement, AttentionCategory category,
                           MinimizedApplication application, AnimalProfile animal);
}
