package org.petadoption.triage.guardrail;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.petadoption.triage.domain.FreeTextSource;
import org.petadoption.triage.domain.PersonalDetail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.petadoption.triage.guardrail.PersonalDetailRedactor.MARKER;

class PersonalDetailRedactorTest {

    private final PersonalDetailRedactor redactor = new PersonalDetailRedactor();

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Le vendredi, je vais à la mosquée avec ma sœur.          | Le vendredi, je vais à [PERSONAL DETAIL REMOVED] avec ma sœur.    | RELIGION
            Pendant le ramadan, je rentre plus tôt.                  | Pendant [PERSONAL DETAIL REMOVED], je rentre plus tôt.             | RELIGION
            Je suis arrivée du Maroc il y a trois ans.               | Je suis [PERSONAL DETAIL REMOVED] il y a trois ans.                | ORIGIN
            Depuis que je suis divorcée, j'habite seule.             | Depuis que [PERSONAL DETAIL REMOVED], j'habite seule.              | FAMILY_SITUATION
            Après mon divorce, j'ai déménagé.                        | Après [PERSONAL DETAIL REMOVED], j'ai déménagé.                    | FAMILY_SITUATION
            Je suis enceinte de quatre mois.                         | [PERSONAL DETAIL REMOVED] de quatre mois.                          | PREGNANCY
            J'ai 72 ans et je marche tous les jours.                 | [PERSONAL DETAIL REMOVED] et je marche tous les jours.             | AGE
            Je vis avec un trouble anxieux, mais je vais bien.       | [PERSONAL DETAIL REMOVED], mais je vais bien.                      | HEALTH
            I moved from Haiti when I was ten.                       | I [PERSONAL DETAIL REMOVED] when I was ten.                        | ORIGIN
            """)
    void replacesTheExpressionAndKeepsTheRestOfTheSentence(String text, String expected, PersonalDetail detail) {
        var result = redactor.redact(text, FreeTextSource.MOTIVATION_LETTER);
        assertThat(result.text()).isEqualTo(expected);
        assertThat(result.removed()).containsEntry(detail, 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Mon ancien chat était malade, je l'ai soigné jusqu'au bout.",
            "Ti-Gris a huit ans et il est très calme.",
            "Mes enfants ont 7 et 10 ans.",
            "Je travaille de 9 h à 17 h, du lundi au vendredi.",
            "Je suis infirmière à l'hôpital du quartier.",
            "J'ai un grand balcon fermé.",
            "Elle a une cour clôturée."})
    void leavesOrdinarySentencesAlone(String text) {
        var result = redactor.redact(text, FreeTextSource.MOTIVATION_LETTER);
        assertThat(result.text()).isEqualTo(text);
        assertThat(result.total()).isZero();
    }

    @org.junit.jupiter.api.Test
    void theMarkerIsWhatAQuoteShows() {
        String text = redactor.redact("Le vendredi, je vais à la mosquée avec ma sœur.", FreeTextSource.MOTIVATION_LETTER).text();
        assertThat(text).contains(MARKER);
    }
}
