package org.petadoption.triage.rules;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.CriterionResult;
import org.petadoption.triage.domain.CriterionType;
import org.petadoption.triage.domain.MissingInformation;
import org.petadoption.triage.i18n.Messages;

import java.util.List;
import java.util.Map;

/**
 * One interview question for each criterion the form left blank. A rule, not the model: the gap
 * is a fact the rules already know, and the question follows from it.
 *
 * Criteria that ask the same thing share a question (both hours-alone criteria; dogs and cats).
 * Gaps in the animal profile give no question here: the applicant cannot answer them.
 */
public class InterviewQuestions {

    private static final Map<CriterionType, String> QUESTION_KEYS = Map.of(
            CriterionType.ADOPTER_IS_ADULT, "question.adult",
            CriterionType.LANDLORD_PERMISSION, "question.landlord",
            CriterionType.MAX_HOURS_ALONE, "question.hoursAlone",
            CriterionType.ANIMAL_HOURS_ALONE, "question.hoursAlone",
            CriterionType.FENCED_YARD_REQUIRED_FOR_DOGS, "question.yard",
            CriterionType.ANIMAL_CHILDREN, "question.children",
            CriterionType.ANIMAL_DOGS, "question.pets",
            CriterionType.ANIMAL_CATS, "question.pets",
            CriterionType.ANIMAL_HOUSING, "question.housing",
            CriterionType.ANIMAL_EXPERIENCE, "question.experience");

    private final Messages messages;

    public InterviewQuestions(Messages messages) {
        this.messages = messages;
    }

    public List<String> forGaps(List<CriterionResult> criteria, AnimalProfile animal) {
        return criteria.stream()
                .filter(result -> result.missingFrom() == MissingInformation.APPLICATION)
                .map(result -> QUESTION_KEYS.get(result.type()))
                .distinct()
                .map(key -> messages.get(key, animal.name()))
                .toList();
    }
}
