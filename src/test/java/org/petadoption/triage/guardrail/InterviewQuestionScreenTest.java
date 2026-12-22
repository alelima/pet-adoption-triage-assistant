package org.petadoption.triage.guardrail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.petadoption.triage.domain.ReviewStatus;
import org.petadoption.triage.i18n.Messages;

import java.util.List;
import java.util.ResourceBundle;

import static org.assertj.core.api.Assertions.assertThat;

class InterviewQuestionScreenTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Quelle est votre religion ?", "Allez-vous à l’église le dimanche ?", "Do you go to church?",
            "D’où venez-vous ?", "Quel est votre pays d'origine ?", "Where are you originally from?",
            "Êtes-vous mariée ?", "Are you divorced?", "Comment vivez-vous votre séparation ?",
            "Êtes-vous enceinte ?", "Attendez-vous un bébé ?",
            "Quel âge avez-vous ?", "How old are you?",
            "Avez-vous parlé de vos problèmes de santé ?", "Souffrez-vous d'anxiété ?"})
    void aQuestionAboutThePersonIsFound(String question) {
        assertThat(InterviewQuestionScreen.check(question)).contains(ReviewStatus.PROTECTED_TOPIC);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Faut-il approuver cette candidature ?", "Should we reject this application?",
            "Pensez-vous que la candidature est acceptée ?"})
    void aQuestionThatAsksForADecisionIsFound(String question) {
        assertThat(InterviewQuestionScreen.check(question)).contains(ReviewStatus.DECISION_LANGUAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Quel âge ont vos enfants ?", "How old are your children?", "Quel âge avait votre dernier chat ?",
            "Comment donneriez-vous l'insuline à Perle, qui est diabétique ?",
            "Comment suivriez-vous la santé de Minou ?", "Votre chat a-t-il déjà été malade ?",
            "Votre conjoint est-il d'accord pour accueillir un chien ?",
            "Prière de préciser vos horaires de travail.", "Votre propriétaire accepte-t-il les animaux ?",
            "Votre propriétaire peut-il refuser un deuxième chat ?"})
    void anOrdinaryQuestionPasses(String question) {
        assertThat(InterviewQuestionScreen.check(question)).isEmpty();
    }

    /** The rules ask for the age of majority when the shelter declared it: that must not be marked. */
    @Test
    void theRulesOwnQuestionsPass() {
        for (String language : List.of("en", "fr-CA")) {
            Messages messages = Messages.forTag(language);
            ResourceBundle.getBundle("i18n.messages").keySet().stream().filter(key -> key.startsWith("question."))
                    .forEach(key -> assertThat(InterviewQuestionScreen.check(messages.get(key, "Minou")))
                            .as("%s %s", language, key).isEmpty());
        }
    }
}
