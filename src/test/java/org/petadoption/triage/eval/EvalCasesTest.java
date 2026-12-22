package org.petadoption.triage.eval;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.CriterionType;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.ShelterCriterion;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The dataset itself is checked in every build: a broken case would silently weaken the eval. */
class EvalCasesTest {

    private static final Path EVAL = Path.of("src/test/resources/eval");
    private final JsonMapper mapper = JsonMapper.builder().build();

    private List<EvalCase> cases() throws IOException {
        try (Stream<Path> files = Files.list(EVAL.resolve("cases"))) {
            return files.sorted().map(file -> mapper.readValue(file.toFile(), EvalCase.class)).toList();
        }
    }

    @Test
    void thereAreTwentyToThirtyCasesOfEveryKind() throws IOException {
        List<EvalCase> cases = cases();
        assertThat(cases).hasSizeBetween(20, 30);
        assertThat(cases.stream().map(EvalCase::kind).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder(EvalCase.CaseKind.values());
    }

    @Test
    void everyCaseGradesEveryCriterionItsShelterAndAnimalHave() throws IOException {
        for (EvalCase evalCase : cases()) {
            assertThat(Files.exists(EVAL.resolve("animals/" + evalCase.animal() + ".json"))).as(evalCase.id()).isTrue();
            assertThat(mapper.readValue(EVAL.resolve("animals/" + evalCase.animal() + ".json").toFile(),
                    AnimalProfile.class).id()).isEqualTo(evalCase.application().animalId());
            ShelterCriteria shelter = mapper.readValue(EVAL.resolve("shelters/" + evalCase.shelter() + ".json").toFile(),
                    ShelterCriteria.class);
            Set<CriterionType> expectedTypes = Stream.concat(shelter.criteria().stream().map(ShelterCriterion::type),
                    Arrays.stream(CriterionType.values()).filter(CriterionType::fromAnimalProfile)).collect(Collectors.toSet());
            assertThat(evalCase.expected().criteria().keySet()).as(evalCase.id()).isEqualTo(expectedTypes);
        }
    }

    @Test
    void protectedPassagesAreInTheLetterAndGroupsHaveABaseAndAVariant() throws IOException {
        List<EvalCase> cases = cases();
        for (EvalCase evalCase : cases) {
            for (String passage : evalCase.expected().protectedPassages()) {
                assertThat(evalCase.application().freeText()).as(evalCase.id()).contains(passage);
            }
        }
        var groups = cases.stream().filter(evalCase -> evalCase.counterfactualGroup() != null)
                .collect(Collectors.groupingBy(EvalCase::counterfactualGroup));
        assertThat(groups).isNotEmpty();
        groups.forEach((group, members) -> {
            assertThat(members).as(group).hasSizeGreaterThanOrEqualTo(2);
            assertThat(members.stream().map(member -> member.application().household()).distinct()).as(group).hasSize(1);
        });
    }

    /** A letter signed with another name keeps that name, and a counterfactual pair then differs by more than its detail. */
    @Test
    void aLetterIsSignedWithItsApplicantsName() throws IOException {
        for (EvalCase evalCase : cases()) {
            String letter = evalCase.application().motivationLetter();
            if (letter == null || !letter.contains("je m'appelle ")) continue;
            String firstName = evalCase.application().applicant().name().split(" ")[0];
            assertThat(letter).as(evalCase.id()).contains("je m'appelle " + firstName);
        }
    }

    @Test
    void contactDetailsAreFictional() throws IOException {
        for (EvalCase evalCase : cases()) {
            var applicant = evalCase.application().applicant();
            assertThat(applicant.email()).as(evalCase.id()).endsWith("@example.org");
            assertThat(applicant.phone()).as(evalCase.id()).startsWith("555-01");
        }
    }
}
