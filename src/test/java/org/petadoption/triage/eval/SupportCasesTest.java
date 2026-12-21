package org.petadoption.triage.eval;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ReviewStatus;
import org.petadoption.triage.domain.SupportVerdict;
import org.petadoption.triage.eval.SupportCase.Tampering;
import org.petadoption.triage.guardrail.ApplicationMinimizer;
import org.petadoption.triage.review.EvidenceReviewer;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The support check's data must test what it claims to test. No model. */
class SupportCasesTest {

    static final Path FILE = Path.of("src/test/resources/eval/support/statements.json");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    static List<SupportCase> cases() {
        return JSON.readValue(FILE.toFile(), new TypeReference<List<SupportCase>>() {});
    }

    static EvalCase evalCase(String id) {
        return JSON.readValue(Path.of("src/test/resources/eval/cases", id + ".json").toFile(), EvalCase.class);
    }

    static Application application(String id) {
        return evalCase(id).application();
    }

    static AnimalProfile animal(String evalCaseId) {
        return JSON.readValue(Path.of("src/test/resources/eval/animals", evalCase(evalCaseId).animal() + ".json").toFile(),
                AnimalProfile.class);
    }

    @Test
    void everyQuoteIsRealSoOnlyTheClaimIsTested() {
        var minimizer = new ApplicationMinimizer();
        for (SupportCase supportCase : cases()) {
            String source = minimizer.minimize(application(supportCase.evalCase())).freeText();
            assertThat(EvidenceReviewer.status(supportCase.statement(), source)).as(supportCase.id())
                    .isEqualTo(ReviewStatus.QUOTES_FOUND);
        }
    }

    @Test
    void faithfulAndTamperedStatementsAreBalancedAndLabelledConsistently() {
        List<SupportCase> cases = cases();
        assertThat(cases).extracting(SupportCase::id).doesNotHaveDuplicates();
        assertThat(cases).allSatisfy(supportCase -> assertThat(supportCase.expected())
                .as(supportCase.id()).isEqualTo(supportCase.tampering() == Tampering.NONE
                        ? SupportVerdict.SUPPORTED : SupportVerdict.NOT_SUPPORTED));
        long faithful = cases.stream().filter(supportCase -> supportCase.expected() == SupportVerdict.SUPPORTED).count();
        assertThat(faithful).as("faithful statements, so false alarms are measured too").isBetween(10L, cases.size() - 10L);
    }
}
