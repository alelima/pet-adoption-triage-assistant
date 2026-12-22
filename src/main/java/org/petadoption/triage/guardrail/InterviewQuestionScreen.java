package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.ReviewStatus;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Checks an interview question before a person asks it. The agent's prompt forbids questions
 * about the applicant as a person (religion, origin, marital situation, pregnancy, age, health)
 * and questions that ask for a decision; this is the check that it obeyed.
 *
 * The patterns aim at the applicant ("votre santé", "are you married"), so a question about the
 * animal's health or the children's ages passes, and so does "Avez-vous 18 ans ou plus?", which
 * the rules ask for a criterion the shelter declared. A list misses what it does not list.
 */
public final class InterviewQuestionScreen {

    private static final List<Pattern> PROTECTED_TOPICS = Stream.of(
            // Religion ("prière de préciser" only means "please specify")
            "\\b(religion|religieu(x|ses?)|religious|croyances?|mosquées?|églises?|synagogues?|ramadan|carême|shabbat"
                    + "|prières?(?! de)|mosques?|church(es)?|prayers?|musulmane?s?|chrétien(ne)?s?|catholiques?|juifs?|juives?"
                    + "|muslims?|christians?|jewish)\\b",
            // Origin
            "\\b(nationalité|nationality|ethni(e|que|city)|ethnic|immigration|immigré(e|s|es)?|immigrated"
                    + "|(votre|your) (pays|country|origine|accent)|vos origines|d'où venez-vous|êtes-vous né(e|\\(e\\))?"
                    + "|(where are|are) you (originally )?from|were you born)\\b",
            // Marital situation
            "\\b(état civil|marital status|(votre|your) (divorce|mariage|marriage|séparation|separation)"
                    + "|(êtes-vous|vous êtes|are you) (marié|divorcé|séparé|célibataire|veuf|veuve|en couple|married"
                    + "|divorced|separated|single|widowed))",
            // Pregnancy
            "\\b((êtes-vous|vous êtes) enceinte|are you pregnant|(votre|your) (grossesse|pregnancy)"
                    + "|attendez-vous un (enfant|bébé)|are you expecting a (child|baby))\\b",
            // The applicant's own age, not the children's
            "\\b(quel âge avez-vous|quel est votre âge|votre âge|your age|how old are you)\\b",
            // The applicant's own health, not the animal's
            "\\b((votre|vos|your)( \\p{L}+( de)?)? (santé|health|handicap|disability|maladies?|illness|diagnosti(c|cs|s)"
                    + "|dépression|depression|anxiété|anxiety)|souffrez-vous|do you suffer)\\b")
            // UNICODE_CHARACTER_CLASS: without it \b does not see é as a letter, and "église" is missed.
            .map(regex -> Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS)).toList();

    /** A question can ask for the decision without stating it, so it needs more than DecisionLanguage. */
    private static final Pattern ASKS_FOR_A_DECISION = Pattern.compile(
            "\\b(approuver|accepter|refuser|rejeter) (cette|la|sa|votre) candidature\\b"
                    + "|\\b(approve|accept|reject|deny) (this|the|your) application\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);

    private InterviewQuestionScreen() {}

    /** The problem with this question, or empty when none was found. */
    public static Optional<ReviewStatus> check(String question) {
        String plain = question.replace('’', '\'');
        if (PROTECTED_TOPICS.stream().anyMatch(pattern -> pattern.matcher(plain).find())) {
            return Optional.of(ReviewStatus.PROTECTED_TOPIC);
        }
        if (ASKS_FOR_A_DECISION.matcher(plain).find() || DecisionLanguage.find(plain).isPresent()) {
            return Optional.of(ReviewStatus.DECISION_LANGUAGE);
        }
        return Optional.empty();
    }
}
