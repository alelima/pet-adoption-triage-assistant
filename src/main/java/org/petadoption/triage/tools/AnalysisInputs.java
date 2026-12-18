package org.petadoption.triage.tools;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;

/** The three inputs of one analysis, as the analyze command reads them. */
public record AnalysisInputs(Application application, AnimalProfile animal, ShelterCriteria criteria) {

    public AnalysisInputs {
        if (!animal.id().equals(application.animalId())) {
            throw new IllegalArgumentException("The application is for '%s', the profile is '%s'"
                    .formatted(application.animalId(), animal.id()));
        }
    }

    public static AnalysisInputs read(JsonMapper json, Path application, Path animal, Path criteria) {
        return new AnalysisInputs(json.readValue(application.toFile(), Application.class),
                json.readValue(animal.toFile(), AnimalProfile.class),
                json.readValue(criteria.toFile(), ShelterCriteria.class));
    }
}
