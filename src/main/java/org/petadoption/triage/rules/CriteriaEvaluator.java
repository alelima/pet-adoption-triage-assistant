package org.petadoption.triage.rules;

import org.petadoption.triage.domain.AnimalProfile;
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
import org.petadoption.triage.domain.MissingInformation;
import org.petadoption.triage.domain.LimitStatus;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.ShelterCriterion;
import org.petadoption.triage.domain.Species;
import org.petadoption.triage.domain.Tenure;
import org.petadoption.triage.i18n.Messages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.petadoption.triage.domain.CriterionStatus.MET;
import static org.petadoption.triage.domain.CriterionStatus.NOT_APPLICABLE;
import static org.petadoption.triage.domain.CriterionStatus.NOT_MET;
import static org.petadoption.triage.domain.CriterionStatus.NO_INFORMATION;

/**
 * Evaluates every criterion from the form and the animal profile, in plain code. Carried over
 * from pet-adoption-matcher's HardConstraintChecker, with two changes:
 * - the output is a status per criterion, not a list of dealbreakers: the shelter sees what is
 *   met, what is not, and what nobody knows yet;
 * - a blank answer is NO_INFORMATION. It never becomes NOT_MET, and it never becomes MET.
 *
 * The rules trust the form. The free text is the agent's job; when it contradicts the form, the
 * contradiction becomes a point of attention, and the status here does not move.
 *
 * The semantics are written down in src/test/resources/eval/README.md, and the eval checks them.
 */
public class CriteriaEvaluator {

    private final Messages messages;

    public CriteriaEvaluator(Messages messages) {
        this.messages = messages;
    }

    /** Shelter criteria first, in the order the shelter declared them, then the animal's needs. */
    public List<CriterionResult> evaluate(Application application, AnimalProfile animal, ShelterCriteria criteria) {
        Household household = application.household() == null ? Rules.BLANK_HOUSEHOLD : application.household();
        List<CriterionResult> results = new ArrayList<>();
        for (ShelterCriterion criterion : criteria.criteria()) {
            results.add(switch (criterion.type()) {
                case ADOPTER_IS_ADULT -> adopterIsAdult(application.applicant() == null ? null : application.applicant().age());
                case LANDLORD_PERMISSION -> landlordPermission(household);
                case MAX_HOURS_ALONE -> shelterMaximumHoursAlone(household.hoursAlonePerDay(), criterion.value());
                case FENCED_YARD_REQUIRED_FOR_DOGS -> fencedYardForDogs(household, animal.species());
                default -> throw new IllegalArgumentException("Not a shelter criterion: " + criterion.type());
            });
        }
        Arrays.stream(CriterionType.values()).filter(CriterionType::fromAnimalProfile)
                .map(type -> animalNeed(type, household, animal)).forEach(results::add);
        return results;
    }

    private CriterionResult animalNeed(CriterionType type, Household household, AnimalProfile animal) {
        return switch (type) {
            case ANIMAL_CHILDREN -> children(household.kidsAges(), animal);
            case ANIMAL_DOGS -> otherPets(type, household.currentPets(), Species.DOG, animal.goodWithDogs());
            case ANIMAL_CATS -> otherPets(type, household.currentPets(), Species.CAT, animal.goodWithCats());
            case ANIMAL_HOUSING -> housing(household.housing(), animal.okApartment());
            case ANIMAL_HOURS_ALONE -> animalHoursAlone(household.hoursAlonePerDay(), Rules.orUnknown(animal.maxHoursAlone()));
            case ANIMAL_EXPERIENCE -> experience(household.experience(), animal.needsExperiencedOwner());
            default -> throw new IllegalArgumentException("Not an animal criterion: " + type);
        };
    }

    private CriterionResult adopterIsAdult(Integer age) {
        CriterionType type = CriterionType.ADOPTER_IS_ADULT;
        if (age == null) return blankInApplication(type, "age.blank");
        return result(type, age >= 18 ? MET : NOT_MET, "age.given", age);
    }

    private CriterionResult landlordPermission(Household household) {
        CriterionType type = CriterionType.LANDLORD_PERMISSION;
        if (household.tenure() == Tenure.OWNER) return result(type, MET, "landlord.owner");
        if (household.landlordAllowsPets() == Compatibility.YES) return result(type, MET, "landlord.allows");
        if (household.tenure() == Tenure.TENANT && household.landlordAllowsPets() == Compatibility.NO) {
            return result(type, NOT_MET, "landlord.forbids");
        }
        return blankInApplication(type, "landlord.blank");
    }

    private CriterionResult shelterMaximumHoursAlone(Integer hours, Integer maximum) {
        CriterionType type = CriterionType.MAX_HOURS_ALONE;
        if (hours == null) return blankInApplication(type, "hours.blank");
        return result(type, hours <= maximum ? MET : NOT_MET, "hours.vsMaximum", hours, maximum);
    }

    private CriterionResult fencedYardForDogs(Household household, Species species) {
        CriterionType type = CriterionType.FENCED_YARD_REQUIRED_FOR_DOGS;
        if (species != Species.DOG) return result(type, NOT_APPLICABLE, "yard.notDog");
        if (household.hasYard() == Compatibility.NO) return result(type, NOT_MET, "yard.none");
        if (household.hasYard() == Compatibility.YES && household.yardFenced() == Compatibility.YES) {
            return result(type, MET, "yard.fenced");
        }
        if (household.hasYard() == Compatibility.YES && household.yardFenced() == Compatibility.NO) {
            return result(type, NOT_MET, "yard.notFenced");
        }
        return blankInApplication(type, "yard.blank");
    }

    private CriterionResult children(List<Integer> kidsAges, AnimalProfile animal) {
        CriterionType type = CriterionType.ANIMAL_CHILDREN;
        if (kidsAges == null) return blankInApplication(type, "children.blank");
        if (kidsAges.isEmpty()) return result(type, MET, "children.none");
        if (animal.goodWithKids() == Compatibility.NO) return result(type, NOT_MET, "children.notGood", kidsAges);
        // A stated minimum age rules out a younger child even when "good with kids" is unknown.
        Limit minimumAge = Rules.orUnknown(animal.minKidsAge());
        if (minimumAge.isLimited() && kidsAges.stream().anyMatch(age -> age < minimumAge.value())) {
            return result(type, NOT_MET, "children.tooYoung", minimumAge.value(), kidsAges);
        }
        if (animal.goodWithKids() == Compatibility.YES) return result(type, MET, "children.ok", kidsAges);
        return unknownInProfile(type, "children.unknown", kidsAges);
    }

    private CriterionResult otherPets(CriterionType type, List<Species> currentPets, Species species,
                                      Compatibility accepted) {
        String speciesName = messages.get("species." + species);
        if (currentPets == null) return blankInApplication(type, "pets.blank");
        if (!currentPets.contains(species)) return result(type, MET, "pets.none", speciesName);
        return switch (Rules.orUnknown(accepted)) {
            case YES -> result(type, MET, "pets.accepted", speciesName);
            case NO -> result(type, NOT_MET, "pets.refused", speciesName);
            case UNKNOWN -> unknownInProfile(type, "pets.unknown", speciesName);
        };
    }

    private CriterionResult housing(Housing housing, Compatibility okApartment) {
        CriterionType type = CriterionType.ANIMAL_HOUSING;
        if (housing == null) return blankInApplication(type, "housing.blank");
        if (housing == Housing.HOUSE) return result(type, MET, "housing.house");
        String housingName = messages.get("housing." + housing);
        return switch (Rules.orUnknown(okApartment)) {
            case YES -> result(type, MET, "housing.apartmentOk", housingName);
            case NO -> result(type, NOT_MET, "housing.apartmentNotOk", housingName);
            case UNKNOWN -> unknownInProfile(type, "housing.apartmentUnknown", housingName);
        };
    }

    private CriterionResult animalHoursAlone(Integer hours, Limit maximum) {
        CriterionType type = CriterionType.ANIMAL_HOURS_ALONE;
        if (hours == null) return blankInApplication(type, "hours.blank");
        if (maximum.isLimited()) return result(type, hours <= maximum.value() ? MET : NOT_MET, "hours.vsMaximum", hours, maximum.value());
        if (maximum.status() == LimitStatus.UNLIMITED) return result(type, MET, "hours.unlimited", hours);
        if (hours == 0) return result(type, MET, "hours.none");
        return unknownInProfile(type, "hours.animalUnknown", hours);
    }

    private CriterionResult experience(Experience experience, ExperienceNeed need) {
        CriterionType type = CriterionType.ANIMAL_EXPERIENCE;
        // Only a requirement is a criterion. A preference is a point of attention for the agent.
        if (need != ExperienceNeed.REQUIRED) return result(type, NOT_APPLICABLE, "experience.notRequired");
        if (experience == null || experience == Experience.UNKNOWN) return blankInApplication(type, "experience.blank");
        if (experience == Experience.EXPERIENCED) return result(type, MET, "experience.enough");
        return result(type, NOT_MET, "experience.notEnough", messages.get("experience." + experience));
    }

    private CriterionResult result(CriterionType type, CriterionStatus status, String key, Object... args) {
        return new CriterionResult(type, status, null, messages.get(key, args));
    }

    /** The form left it blank: a question for the interview. */
    private CriterionResult blankInApplication(CriterionType type, String key) {
        return new CriterionResult(type, NO_INFORMATION, MissingInformation.APPLICATION, messages.get(key));
    }

    /** The animal profile does not say: for the shelter's team, not for the applicant. */
    private CriterionResult unknownInProfile(CriterionType type, String key, Object... args) {
        return new CriterionResult(type, NO_INFORMATION, MissingInformation.ANIMAL_PROFILE, messages.get(key, args));
    }

    private static final class Rules {
        /** A form with no household section: every answer blank. */
        static final Household BLANK_HOUSEHOLD = new Household(null, null, null, null, null, null, null, null, null);

        /** A missing field counts as "don't know", never as "no limit" or "compatible". */
        static Limit orUnknown(Limit limit) {
            return limit == null ? Limit.UNKNOWN : limit;
        }

        static Compatibility orUnknown(Compatibility compatibility) {
            return compatibility == null ? Compatibility.UNKNOWN : compatibility;
        }
    }
}
