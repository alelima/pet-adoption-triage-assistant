package org.petadoption.triage.analysis;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;

/**
 * The seam the evals measure. The single-agent analysis implements it first; a multi-agent
 * variant can implement it later and be compared on the same eval cases.
 */
public interface ApplicationAnalyzer {

    /** A stable, short name, shown in reports (e.g. "rules-only", "single-agent"). */
    String name();

    Analysis analyze(Application application, AnimalProfile animal, ShelterCriteria criteria);
}
