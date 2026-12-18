package org.petadoption.triage.rules;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Applicant;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.Compatibility;
import org.petadoption.triage.domain.CriterionType;
import org.petadoption.triage.domain.Experience;
import org.petadoption.triage.domain.ExperienceNeed;
import org.petadoption.triage.domain.Household;
import org.petadoption.triage.domain.Housing;
import org.petadoption.triage.domain.Limit;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.ShelterCriterion;
import org.petadoption.triage.domain.Species;
import org.petadoption.triage.domain.Tenure;
import org.petadoption.triage.i18n.Messages;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InterviewQuestionsTest {

    private static final ShelterCriteria SHELTER = new ShelterCriteria("test", List.of(
            new ShelterCriterion(CriterionType.ADOPTER_IS_ADULT, null),
            new ShelterCriterion(CriterionType.MAX_HOURS_ALONE, 8)));

    private final Messages messages = Messages.forTag("fr-CA");
    private final CriteriaEvaluator evaluator = new CriteriaEvaluator(messages);
    private final InterviewQuestions questions = new InterviewQuestions(messages);

    private static AnimalProfile cat(Limit hoursAlone, Compatibility dogs) {
        return new AnimalProfile("mimi", "Mimi", Species.CAT, null, null, null, null, Compatibility.YES, Limit.UNLIMITED,
                dogs, Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, hoursAlone,
                List.of(), List.of(), List.of(), List.of(), "fr");
    }

    private List<String> questionsFor(Integer age, Household household, AnimalProfile animal) {
        var application = new Application("app", "mimi", new Applicant("Test", "t@example.org", "555-0100", age),
                household, "", null);
        return questions.forGaps(evaluator.evaluate(application, animal, SHELTER), animal);
    }

    @Test
    void aCompleteFormGivesNoQuestion() {
        var household = new Household(Housing.HOUSE, Tenure.OWNER, null, null, null, List.of(), List.of(), 4, Experience.SOME);
        assertThat(questionsFor(30, household, cat(Limit.of(8), Compatibility.YES))).isEmpty();
    }

    @Test
    void eachBlankAnswerGivesOneQuestionEvenWhenTwoCriteriaNeedIt() {
        var household = new Household(Housing.HOUSE, Tenure.OWNER, null, null, null, List.of(), null, null, Experience.SOME);
        assertThat(questionsFor(null, household, cat(Limit.of(8), Compatibility.YES))).containsExactly(
                "Avez-vous 18 ans ou plus?",
                "Combien d'heures par jour Mimi serait-il seul?",
                "Avez-vous d'autres animaux à la maison? Lesquels?");
    }

    @Test
    void aGapInTheAnimalProfileIsNotAskedToTheApplicant() {
        var household = new Household(Housing.HOUSE, Tenure.OWNER, null, null, null, List.of(), List.of(Species.DOG), 6, Experience.SOME);
        var unknownAnimal = cat(Limit.UNKNOWN, Compatibility.UNKNOWN);
        var application = new Application("app", "mimi", new Applicant("Test", "t@example.org", "555-0100", 30), household, "", null);
        assertThat(evaluator.evaluate(application, unknownAnimal, SHELTER))
                .filteredOn(result -> result.type() == CriterionType.ANIMAL_DOGS || result.type() == CriterionType.ANIMAL_HOURS_ALONE)
                .extracting(result -> result.missingFrom().name()).containsOnly("ANIMAL_PROFILE");
        assertThat(questionsFor(30, household, unknownAnimal)).isEmpty();
    }
}
