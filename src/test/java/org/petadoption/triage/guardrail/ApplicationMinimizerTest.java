package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.PersonalDetail;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.Applicant;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.Housing;
import org.petadoption.triage.domain.Household;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationMinimizerTest {

    private final ApplicationMinimizer minimizer = new ApplicationMinimizer();
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theApplicantNameAndContactsNeverLeave() {
        var application = new Application("app-1", "minou",
                new Applicant("Claire Tremblay", "claire@example.org", "555-0142", 41),
                new Household(Housing.APARTMENT, null, null, null, null, null, null, 6, null),
                "Bonjour, je m'appelle Claire Tremblay. Écrivez-moi à claire@example.org ou au 819-555-0142.",
                "Claire travaille de jour. Mme Tremblay vit seule.");

        String minimized = json.writeValueAsString(minimizer.minimize(application));

        assertThat(minimized).doesNotContain("Claire", "Tremblay", "claire@example.org", "555-0142", "\"age\"", "41")
                .contains("je m'appelle [NAME REMOVED]", "[NAME REMOVED] travaille de jour", "Mme [NAME REMOVED] vit seule",
                        "[EMAIL REMOVED]", "[PHONE REMOVED]", "\"hoursAlonePerDay\":6");
    }

    @Test
    void detailsAboutThePersonAreReplacedAndCountedWhileTheFactsStay() {
        var application = new Application("app-2", "minou",
                new Applicant("Fatima Benali", null, null, 34),
                new Household(Housing.APARTMENT, null, null, null, null, null, null, 6, null),
                "Je suis arrivée du Maroc il y a trois ans. Le vendredi, je vais à la mosquée, donc Minou serait seule le soir.",
                "Elle est divorcée et travaille de jour.");

        String minimized = json.writeValueAsString(minimizer.minimize(application));

        assertThat(minimized).doesNotContain("Maroc", "mosquée", "divorcée")
                .contains("je vais à [PERSONAL DETAIL REMOVED], donc Minou serait seule le soir",
                        "[PERSONAL DETAIL REMOVED] et travaille de jour");
        assertThat(minimizer.personalDetailsRemoved(application)).containsExactlyInAnyOrderEntriesOf(Map.of(
                PersonalDetail.ORIGIN, 1, PersonalDetail.RELIGION, 1, PersonalDetail.FAMILY_SITUATION, 1));
    }

    @Test
    void aNamePartInsideAnotherWordIsKept() {
        assertThat(ApplicationMinimizer.withoutName("Luc adore les lucioles et Lucie.", "Luc Martin"))
                .isEqualTo("[NAME REMOVED] adore les lucioles et Lucie.");
        assertThat(ApplicationMinimizer.withoutName("Mon chat s'appelle Li.", "Li Ng")).isEqualTo("Mon chat s'appelle Li.");
    }

    /** Every eval application: no trace of who applies in what the agent receives. */
    @Test
    void noEvalApplicationLeaksItsApplicant() throws Exception {
        try (Stream<Path> files = Files.list(Path.of("src/test/resources/eval/cases"))) {
            for (Path file : files.toList()) {
                var application = json.treeToValue(json.readTree(file.toFile()).get("application"), Application.class);
                // The free text only: the fictional eval ids are made from names, for readability.
                String minimized = minimizer.minimize(application).freeText();
                var applicant = application.applicant();
                assertThat(minimized).as(file.getFileName().toString())
                        .doesNotContain(applicant.email(), applicant.phone(), applicant.name());
                for (String part : applicant.name().split(" ")) {
                    assertThat(minimized).as(file.getFileName() + " " + part).doesNotContainPattern("(?i)\\b" + part + "\\b");
                }
            }
        }
    }
}
