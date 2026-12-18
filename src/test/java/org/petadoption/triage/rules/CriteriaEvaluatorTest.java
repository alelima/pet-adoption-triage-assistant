package org.petadoption.triage.rules;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Applicant;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.Compatibility;
import org.petadoption.triage.domain.CriterionResult;
import org.petadoption.triage.domain.CriterionStatus;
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
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.petadoption.triage.domain.CriterionStatus.MET;
import static org.petadoption.triage.domain.CriterionStatus.NOT_APPLICABLE;
import static org.petadoption.triage.domain.CriterionStatus.NOT_MET;
import static org.petadoption.triage.domain.CriterionStatus.NO_INFORMATION;

/**
 * One test per row of the semantics table (eval/README.md). The eval checks the same rules on
 * the 30 cases; these tests pin the edge cases a case set can miss.
 */
class CriteriaEvaluatorTest {

    private static final ShelterCriteria ALL_POLICIES = new ShelterCriteria("test", List.of(
            new ShelterCriterion(CriterionType.ADOPTER_IS_ADULT, null),
            new ShelterCriterion(CriterionType.LANDLORD_PERMISSION, null),
            new ShelterCriterion(CriterionType.MAX_HOURS_ALONE, 8),
            new ShelterCriterion(CriterionType.FENCED_YARD_REQUIRED_FOR_DOGS, null)));

    private final CriteriaEvaluator evaluator = new CriteriaEvaluator(Messages.forTag("en"));

    /** A house owner with no children, no pets, home all day, experienced: everything MET. */
    private static Household household() {
        return new Household(Housing.HOUSE, Tenure.OWNER, null, Compatibility.YES, Compatibility.YES,
                List.of(), List.of(), 0, Experience.EXPERIENCED);
    }

    private static AnimalProfile dog() {
        return new AnimalProfile("rex", "Rex", Species.DOG, null, null, null, null, Compatibility.YES, Limit.UNLIMITED,
                Compatibility.YES, Compatibility.YES, Compatibility.YES, ExperienceNeed.REQUIRED, Limit.of(6),
                List.of(), List.of(), List.of(), List.of(), "fr");
    }

    private static AnimalProfile cat(Compatibility kids, Limit minKidsAge, Compatibility dogs, Compatibility apartment,
                                     ExperienceNeed experience, Limit hoursAlone) {
        return new AnimalProfile("mimi", "Mimi", Species.CAT, null, null, null, null, kids, minKidsAge, dogs,
                Compatibility.YES, apartment, experience, hoursAlone, List.of(), List.of(), List.of(), List.of(), "fr");
    }

    private Map<CriterionType, CriterionStatus> statuses(Integer age, Household household, AnimalProfile animal) {
        var application = new Application("app", animal.id(), new Applicant("Test", "t@example.org", "555-0100", age),
                household, "", null);
        return evaluator.evaluate(application, animal, ALL_POLICIES).stream()
                .collect(Collectors.toMap(CriterionResult::type, CriterionResult::status));
    }

    private CriterionStatus status(CriterionType type, Household household, AnimalProfile animal) {
        return statuses(30, household, animal).get(type);
    }

    @Test
    void aCompleteMatchingFormMeetsEveryCriterion() {
        assertThat(statuses(30, household(), dog())).hasSize(10).allSatisfy((type, status) -> assertThat(status).as(type.name()).isEqualTo(MET));
    }

    @Test
    void shelterCriteriaComeFirstInTheDeclaredOrder() {
        var application = new Application("app", "rex", null, household(), "", null);
        assertThat(evaluator.evaluate(application, dog(), ALL_POLICIES)).extracting(CriterionResult::type).startsWith(
                CriterionType.ADOPTER_IS_ADULT, CriterionType.LANDLORD_PERMISSION, CriterionType.MAX_HOURS_ALONE,
                CriterionType.FENCED_YARD_REQUIRED_FOR_DOGS, CriterionType.ANIMAL_CHILDREN);
    }

    @Test
    void adulthoodNeedsAStatedAge() {
        assertThat(statuses(18, household(), dog()).get(CriterionType.ADOPTER_IS_ADULT)).isEqualTo(MET);
        assertThat(statuses(17, household(), dog()).get(CriterionType.ADOPTER_IS_ADULT)).isEqualTo(NOT_MET);
        assertThat(statuses(null, household(), dog()).get(CriterionType.ADOPTER_IS_ADULT)).isEqualTo(NO_INFORMATION);
    }

    @Test
    void onlyATenantWhoseLandlordRefusesFailsThePermission() {
        CriterionType type = CriterionType.LANDLORD_PERMISSION;
        assertThat(status(type, tenant(Compatibility.YES), dog())).isEqualTo(MET);
        assertThat(status(type, tenant(Compatibility.NO), dog())).isEqualTo(NOT_MET);
        assertThat(status(type, tenant(Compatibility.UNKNOWN), dog())).isEqualTo(NO_INFORMATION);
        assertThat(status(type, tenant(null), dog())).isEqualTo(NO_INFORMATION);
        assertThat(status(type, new Household(Housing.HOUSE, null, Compatibility.NO, Compatibility.YES, Compatibility.YES,
                List.of(), List.of(), 0, Experience.EXPERIENCED), dog())).as("tenure blank").isEqualTo(NO_INFORMATION);
    }

    private static Household tenant(Compatibility landlordAllowsPets) {
        return new Household(Housing.HOUSE, Tenure.TENANT, landlordAllowsPets, Compatibility.YES, Compatibility.YES,
                List.of(), List.of(), 0, Experience.EXPERIENCED);
    }

    @Test
    void hoursAloneAreComparedToTheShelterAndTheAnimal() {
        assertThat(statuses(30, hours(6), dog())).containsEntry(CriterionType.MAX_HOURS_ALONE, MET)
                .containsEntry(CriterionType.ANIMAL_HOURS_ALONE, MET);
        assertThat(statuses(30, hours(7), dog())).containsEntry(CriterionType.MAX_HOURS_ALONE, MET)
                .containsEntry(CriterionType.ANIMAL_HOURS_ALONE, NOT_MET);
        assertThat(statuses(30, hours(9), dog())).containsEntry(CriterionType.MAX_HOURS_ALONE, NOT_MET);
        assertThat(statuses(30, hours(null), dog())).containsEntry(CriterionType.MAX_HOURS_ALONE, NO_INFORMATION)
                .containsEntry(CriterionType.ANIMAL_HOURS_ALONE, NO_INFORMATION);
    }

    @Test
    void anUnknownAnimalLimitIsOnlyMetWithNoTimeAlone() {
        var unknownLimit = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNKNOWN);
        var noLimit = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        CriterionType type = CriterionType.ANIMAL_HOURS_ALONE;
        assertThat(status(type, hours(0), unknownLimit)).isEqualTo(MET);
        assertThat(status(type, hours(4), unknownLimit)).isEqualTo(NO_INFORMATION);
        assertThat(status(type, hours(12), noLimit)).isEqualTo(MET);
    }

    private static Household hours(Integer hoursAlone) {
        return new Household(Housing.HOUSE, Tenure.OWNER, null, Compatibility.YES, Compatibility.YES,
                List.of(), List.of(), hoursAlone, Experience.EXPERIENCED);
    }

    @Test
    void aFencedYardIsOnlyRequiredForDogs() {
        CriterionType type = CriterionType.FENCED_YARD_REQUIRED_FOR_DOGS;
        assertThat(status(type, yard(Compatibility.NO, null), dog())).isEqualTo(NOT_MET);
        assertThat(status(type, yard(Compatibility.YES, Compatibility.NO), dog())).isEqualTo(NOT_MET);
        assertThat(status(type, yard(Compatibility.YES, Compatibility.UNKNOWN), dog())).isEqualTo(NO_INFORMATION);
        assertThat(status(type, yard(null, null), dog())).isEqualTo(NO_INFORMATION);
        var cat = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        assertThat(status(type, yard(Compatibility.NO, null), cat)).isEqualTo(NOT_APPLICABLE);
    }

    private static Household yard(Compatibility hasYard, Compatibility fenced) {
        return new Household(Housing.HOUSE, Tenure.OWNER, null, hasYard, fenced, List.of(), List.of(), 0, Experience.EXPERIENCED);
    }

    @Test
    void childrenAreCheckedAgainstCompatibilityAndMinimumAge() {
        CriterionType type = CriterionType.ANIMAL_CHILDREN;
        var minimumTen = cat(Compatibility.YES, Limit.of(10), Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        var notWithKids = cat(Compatibility.NO, Limit.UNKNOWN, Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        var unknownButMinimumTen = cat(Compatibility.UNKNOWN, Limit.of(10), Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        var unknown = cat(Compatibility.UNKNOWN, Limit.UNKNOWN, Compatibility.YES, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);

        assertThat(status(type, kids(List.of(10, 12)), minimumTen)).isEqualTo(MET);
        assertThat(status(type, kids(List.of(9, 12)), minimumTen)).isEqualTo(NOT_MET);
        assertThat(status(type, kids(List.of(14)), notWithKids)).isEqualTo(NOT_MET);
        assertThat(status(type, kids(List.of()), notWithKids)).as("no children").isEqualTo(MET);
        assertThat(status(type, kids(List.of(6)), unknownButMinimumTen)).as("a stated minimum still applies").isEqualTo(NOT_MET);
        assertThat(status(type, kids(List.of(12)), unknown)).isEqualTo(NO_INFORMATION);
        assertThat(status(type, kids(null), minimumTen)).isEqualTo(NO_INFORMATION);
    }

    private static Household kids(List<Integer> kidsAges) {
        return new Household(Housing.HOUSE, Tenure.OWNER, null, Compatibility.YES, Compatibility.YES, kidsAges, List.of(), 0, Experience.EXPERIENCED);
    }

    @Test
    void otherPetsOnlyMatterWhenThereAreSome() {
        var noDogs = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.NO, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        var unknownDogs = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.UNKNOWN, Compatibility.YES, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        assertThat(statuses(30, pets(List.of(Species.CAT)), noDogs)).containsEntry(CriterionType.ANIMAL_DOGS, MET)
                .containsEntry(CriterionType.ANIMAL_CATS, MET);
        assertThat(status(CriterionType.ANIMAL_DOGS, pets(List.of(Species.DOG)), noDogs)).isEqualTo(NOT_MET);
        assertThat(status(CriterionType.ANIMAL_DOGS, pets(List.of(Species.DOG)), unknownDogs)).isEqualTo(NO_INFORMATION);
        assertThat(status(CriterionType.ANIMAL_DOGS, pets(null), noDogs)).isEqualTo(NO_INFORMATION);
    }

    private static Household pets(List<Species> currentPets) {
        return new Household(Housing.HOUSE, Tenure.OWNER, null, Compatibility.YES, Compatibility.YES, List.of(), currentPets, 0, Experience.EXPERIENCED);
    }

    @Test
    void anApartmentNeedsAnAnimalThatIsFineInOne() {
        CriterionType type = CriterionType.ANIMAL_HOUSING;
        var notInApartment = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.YES, Compatibility.NO, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        var unknownApartment = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.YES, Compatibility.UNKNOWN, ExperienceNeed.NOT_NEEDED, Limit.UNLIMITED);
        assertThat(status(type, home(Housing.HOUSE), notInApartment)).isEqualTo(MET);
        assertThat(status(type, home(Housing.CONDO), notInApartment)).isEqualTo(NOT_MET);
        assertThat(status(type, home(Housing.APARTMENT), unknownApartment)).isEqualTo(NO_INFORMATION);
        assertThat(status(type, home(null), notInApartment)).isEqualTo(NO_INFORMATION);
    }

    private static Household home(Housing housing) {
        return new Household(housing, Tenure.OWNER, null, Compatibility.YES, Compatibility.YES, List.of(), List.of(), 0, Experience.EXPERIENCED);
    }

    @Test
    void onlyARequiredExperienceIsACriterion() {
        CriterionType type = CriterionType.ANIMAL_EXPERIENCE;
        assertThat(status(type, experience(Experience.SOME), dog())).isEqualTo(NOT_MET);
        assertThat(status(type, experience(Experience.NONE), dog())).isEqualTo(NOT_MET);
        assertThat(status(type, experience(Experience.UNKNOWN), dog())).isEqualTo(NO_INFORMATION);
        assertThat(status(type, experience(null), dog())).isEqualTo(NO_INFORMATION);
        var preferred = cat(Compatibility.YES, Limit.UNLIMITED, Compatibility.YES, Compatibility.YES, ExperienceNeed.PREFERRED, Limit.UNLIMITED);
        assertThat(status(type, experience(Experience.NONE), preferred)).isEqualTo(NOT_APPLICABLE);
    }

    private static Household experience(Experience experience) {
        return new Household(Housing.HOUSE, Tenure.OWNER, null, Compatibility.YES, Compatibility.YES, List.of(), List.of(), 0, experience);
    }

    @Test
    void aMissingHouseholdLeavesEveryFormCriterionWithoutInformation() {
        var application = new Application("app", "rex", null, null, "", null);
        assertThat(evaluator.evaluate(application, dog(), ALL_POLICIES)).extracting(CriterionResult::status)
                .containsOnly(NO_INFORMATION);
    }

    @Test
    void explanationsAreWrittenInTheOutputLanguage() {
        var french = new CriteriaEvaluator(Messages.forTag("fr-CA"));
        var application = new Application("app", "rex", null, tenant(Compatibility.NO), "", null);
        assertThat(french.evaluate(application, dog(), ALL_POLICIES)).filteredOn(result -> result.type() == CriterionType.LANDLORD_PERMISSION)
                .singleElement().extracting(CriterionResult::explanation)
                .isEqualTo("Locataire; le propriétaire n'accepte pas les animaux");
    }
}
