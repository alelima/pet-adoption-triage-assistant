package org.petadoption.triage.tools;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.Household;
import org.petadoption.triage.domain.Identifiers;
import org.petadoption.triage.domain.ShelterCriteria;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;

/**
 * The three inputs of one analysis, as the analyze command reads them. They are checked here,
 * before any rule or model runs. A blank answer is fine (the rules report "no information"); a
 * wrong one is refused, because the rules would turn it into a wrong status: -1 hours alone is
 * within every maximum.
 */
public record AnalysisInputs(Application application, AnimalProfile animal, ShelterCriteria criteria) {

    public AnalysisInputs {
        if (application == null || animal == null || criteria == null) {
            throw new IllegalArgumentException("An analysis needs an application, an animal and criteria");
        }
        Identifiers.require("The application's id", application.id());
        Identifiers.require("The animal's id", animal.id());
        if (!animal.id().equals(application.animalId())) {
            throw new IllegalArgumentException("The application is for '%s', the profile is '%s'"
                    .formatted(application.animalId(), animal.id()));
        }
        if (animal.name() == null || animal.name().isBlank()) throw new IllegalArgumentException("The animal has no name");
        // Without a species, a dog would silently escape the fenced-yard criterion.
        if (animal.species() == null) throw new IllegalArgumentException("The animal has no species");
        if (application.applicant() != null) requireRange("applicant.age", application.applicant().age(), 0, 130);
        checkHousehold(application.household());
    }

    private static void checkHousehold(Household household) {
        if (household == null) return;
        requireRange("household.hoursAlonePerDay", household.hoursAlonePerDay(), 0, 24);
        if (household.kidsAges() != null) {
            for (Integer age : household.kidsAges()) {
                if (age == null) throw new IllegalArgumentException("household.kidsAges has an empty entry");
                requireRange("household.kidsAges", age, 0, 130);
            }
        }
        if (household.currentPets() != null && household.currentPets().stream().anyMatch(pet -> pet == null)) {
            throw new IllegalArgumentException("household.currentPets has an empty entry");
        }
    }

    /** The error names the field, never the value: it is personal data, and errors are logged. */
    private static void requireRange(String field, Integer value, int minimum, int maximum) {
        if (value != null && (value < minimum || value > maximum)) {
            throw new IllegalArgumentException("%s must be from %d to %d".formatted(field, minimum, maximum));
        }
    }

    public static AnalysisInputs read(JsonMapper json, Path application, Path animal, Path criteria) {
        return new AnalysisInputs(readFile(json, application, Application.class),
                readFile(json, animal, AnimalProfile.class), readFile(json, criteria, ShelterCriteria.class));
    }

    /**
     * An unknown field is refused: "hoursAlone" instead of "hoursAlonePerDay" would otherwise be
     * dropped, and the report would say the applicant left it blank.
     */
    private static <T> T readFile(JsonMapper json, Path file, Class<T> type) {
        try {
            return json.readerFor(type).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(file.toFile());
        } catch (JacksonException failure) {
            // Jackson's message can repeat the value, which is personal data: only the place is kept,
            // and the reason when it comes from our own checks.
            String reason = failure.getCause() != null && failure.getCause().getClass() == IllegalArgumentException.class
                    ? failure.getCause().getMessage() : failure.getClass().getSimpleName();
            throw new IllegalArgumentException("%s is not a valid %s: %s %s".formatted(file, type.getSimpleName(), reason,
                    failure.getPathReference()));
        }
    }
}
