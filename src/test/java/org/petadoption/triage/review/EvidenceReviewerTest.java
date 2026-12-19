package org.petadoption.triage.review;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.analysis.AnalysisMarkdown;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.AttentionPoint;
import org.petadoption.triage.domain.ReviewStatus;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.domain.Statement;
import org.petadoption.triage.domain.StatementPart;
import org.petadoption.triage.domain.StatementReview;
import org.petadoption.triage.i18n.Messages;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.petadoption.triage.domain.ReviewStatus.NO_QUOTE;
import static org.petadoption.triage.domain.ReviewStatus.QUOTES_FOUND;
import static org.petadoption.triage.domain.ReviewStatus.QUOTE_NOT_FOUND;

/**
 * Analyses tampered with by hand, against the example application, whose letter says among
 * other things « Je travaille de la maison trois jours par semaine. »
 */
class EvidenceReviewerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Application CLAIRE = read("examples/application-claire.json", Application.class);
    private static final String REAL = "Je travaille de la maison trois jours par semaine.";

    private final EvidenceReviewer reviewer = new EvidenceReviewer();

    @Test
    void aQuoteFromTheLetterIsFoundIgnoringCaseAndPunctuation() {
        assertThat(statusOf(REAL.toUpperCase().replace(".", ""))).isEqualTo(QUOTES_FOUND);
    }

    @Test
    void anInventedQuoteIsMarked() {
        assertThat(statusOf("Je suis à la maison tous les jours.")).isEqualTo(QUOTE_NOT_FOUND);
    }

    @Test
    void oneInventedQuoteAmongRealOnesIsEnoughToMarkTheStatement() {
        Statement statement = new Statement("Télétravail.", List.of(REAL, "et le week-end aussi"));
        assertThat(review(List.of(statement), List.of()).review()).extracting(StatementReview::status)
                .containsExactly(QUOTE_NOT_FOUND);
    }

    @Test
    void aStatementWithoutQuotesOrWithBlankOnesIsMarked() {
        Analysis reviewed = review(List.of(new Statement("Sans citation.", List.of()),
                new Statement("Citation vide.", List.of(" "))), List.of());
        assertThat(reviewed.review()).extracting(StatementReview::status).containsExactly(NO_QUOTE, NO_QUOTE);
    }

    @Test
    void theFormIsNotASource() {
        // "APARTMENT" is in the form, not in the letter or the notes: quoting it proves nothing.
        assertThat(statusOf("APARTMENT")).isEqualTo(QUOTE_NOT_FOUND);
    }

    @Test
    void theApplicantsNameIsQuotedAsTheAgentSawIt() {
        String letter = CLAIRE.motivationLetter();
        String withName = letter.substring(0, letter.indexOf('.') + 1);
        // The agent read the minimized text: a quote with the placeholder is the faithful one.
        assertThat(statusOf(withName.replace(CLAIRE.applicant().name().split(" ")[0], "[NAME REMOVED]")))
                .as("quote: %s", withName).isEqualTo(QUOTES_FOUND);
    }

    @Test
    void summaryAndPointsOfAttentionArePointedToByPartAndIndex() {
        Analysis reviewed = review(List.of(new Statement("A", List.of(REAL)), new Statement("B", List.of())),
                List.of(new AttentionPoint(AttentionCategory.TIME_ALONE, "C", List.of("inventé"))));
        assertThat(reviewed.review()).containsExactly(
                new StatementReview(StatementPart.SUMMARY, 0, QUOTES_FOUND),
                new StatementReview(StatementPart.SUMMARY, 1, NO_QUOTE),
                new StatementReview(StatementPart.ATTENTION_POINT, 0, QUOTE_NOT_FOUND));
        assertThat(reviewed.summary()).as("the reviewer marks; it removes nothing").hasSize(2);
    }

    @Test
    void theReportMarksWhatCouldNotBeChecked() {
        Analysis reviewed = review(List.of(new Statement("Vrai.", List.of(REAL)), new Statement("Faux.", List.of("inventé"))),
                List.of(new AttentionPoint(AttentionCategory.HOUSING, "Rien.", List.of())));
        String markdown = new AnalysisMarkdown(Messages.forTag("fr-CA")).render(reviewed,
                read("examples/animal-minou.json", AnimalProfile.class), read("examples/criteria-refuge-a.json", ShelterCriteria.class));
        assertThat(markdown).contains("Faux. — _Cité : « inventé »_ **⚠ une citation ne se trouve pas dans la candidature**",
                "Rien. **⚠ aucune citation**", "les citations de 1 affirmations sur 3");
        assertThat(markdown).doesNotContain("Vrai. — _Cité : « " + REAL + " »_ **⚠");
    }

    @Test
    void theReportSaysSoWhenEveryQuoteIsFound() {
        Analysis reviewed = review(List.of(new Statement("Vrai.", List.of(REAL))), List.of());
        String markdown = new AnalysisMarkdown(Messages.forTag("fr-CA")).render(reviewed,
                read("examples/animal-minou.json", AnimalProfile.class), read("examples/criteria-refuge-a.json", ShelterCriteria.class));
        assertThat(markdown).contains("les citations des 1 affirmations se trouvent dans la candidature.").doesNotContain("⚠");
    }

    @Test
    void theReviewSurvivesJson() {
        Analysis reviewed = review(List.of(new Statement("A", List.of(REAL))), List.of());
        assertThat(JSON.readValue(JSON.writeValueAsString(reviewed), Analysis.class)).isEqualTo(reviewed);
    }

    private ReviewStatus statusOf(String quote) {
        return review(List.of(new Statement("S", List.of(quote))), List.of()).review().getFirst().status();
    }

    private Analysis review(List<Statement> summary, List<AttentionPoint> points) {
        Analysis analysis = new Analysis(CLAIRE.id(), CLAIRE.animalId(), summary, List.of(), points, List.of(), "test");
        return reviewer.review(analysis, CLAIRE);
    }

    private static <T> T read(String path, Class<T> type) {
        return JSON.readValue(Path.of(path).toFile(), type);
    }
}
