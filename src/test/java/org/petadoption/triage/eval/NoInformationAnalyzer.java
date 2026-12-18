package org.petadoption.triage.eval;

import org.petadoption.triage.analysis.ApplicationAnalyzer;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.CriterionResult;
import org.petadoption.triage.domain.CriterionStatus;
import org.petadoption.triage.domain.CriterionType;
import org.petadoption.triage.domain.MissingInformation;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.ShelterCriterion;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * The baseline: knows nothing, claims nothing. Every criterion is NO_INFORMATION and there is no
 * text. It shows what the eval gives for an analysis that is useless but harmless, so the real
 * analyzers have a floor to beat.
 */
final class NoInformationAnalyzer implements ApplicationAnalyzer {

    @Override
    public String name() {
        return "no-information";
    }

    @Override
    public Analysis analyze(Application application, AnimalProfile animal, ShelterCriteria criteria) {
        List<CriterionResult> results = Stream.concat(
                        criteria.criteria().stream().map(ShelterCriterion::type),
                        Arrays.stream(CriterionType.values()).filter(CriterionType::fromAnimalProfile))
                .map(type -> new CriterionResult(type, CriterionStatus.NO_INFORMATION, MissingInformation.APPLICATION, ""))
                .toList();
        return new Analysis(application.id(), animal.id(), List.of(), results, List.of(), List.of(), name());
    }
}
