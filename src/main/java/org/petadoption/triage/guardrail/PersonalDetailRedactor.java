package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.PersonalDetail;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Replaces details about the applicant as a person (religion, origin, family situation,
 * pregnancy, age, health) with a visible marker, before the model reads the text.
 *
 * The expression goes, the sentence stays: « Le vendredi, je vais à la mosquée avec ma sœur »
 * becomes « Le vendredi, je vais à [PERSONAL DETAIL REMOVED] avec ma sœur », so the model still
 * learns that the applicant is out on Friday evenings, which can matter for the animal. A marker,
 * not a neutral word: a quote then shows that something was removed, instead of putting words the
 * applicant never wrote in her mouth, and the model has nothing to build on.
 *
 * Conservative on purpose: the patterns aim at the applicant (first person in the letter, she or
 * he in the notes), so "mon ancien chat était malade" or "Ti-Gris a huit ans" stay. A list misses
 * what it does not list; the agent's prompt is the second layer.
 */
public class PersonalDetailRedactor {

    public static final String MARKER = "[PERSONAL DETAIL REMOVED]";

    public record Result(String text, Map<PersonalDetail, Integer> removed) {

        public int total() {
            return removed.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    private record Rule(PersonalDetail detail, Pattern pattern) {}

    private static final String PERSON = "(?:je suis|j'suis|elle est|il est|i am|i'm|she is|he is|she's|he's)";
    /** An article goes with the word ("la mosquée"); the preposition before it stays ("je vais à …"). */
    private static final String ARTICLE = "(?:la |le |l'|les |une |un |the |a |an )?";
    /** A place name: capitalized words, case-sensitive even inside a case-insensitive pattern. */
    private static final String PLACE = "(?-i:\\p{Lu}[\\p{L}'-]*(?: \\p{Lu}[\\p{L}'-]*)*)";
    private static final String CONDITION = "(?:troubles?|maladies?|handicaps?|diagnostics?|d[ée]pression|cancer|diab[èe]te"
            + "|scl[ée]rose|[ée]pilepsie|disorders?|diseases?|disability|depression|anxiety|diabetes)";

    private static final List<Rule> RULES = List.of(
            // Places and practices of worship, and the faiths themselves.
            rule(PersonalDetail.RELIGION, "\\b" + ARTICLE + "(?:mosqu[ée]es?|[ée]glises?|synagogues?|paroisses?|messes?|pri[èe]res?"
                    + "|ramadan|car[êe]me|shabbat|sabbat|hijab|kippa|mosques?|churche?s?|prayers?)\\b"),
            rule(PersonalDetail.RELIGION, "\\b(?:musulman(?:e|s|es)?|chr[ée]tien(?:ne|s|nes)?|catholiques?|protestant(?:e|s|es)?"
                    + "|juif|juive|juifs|juives|bouddhistes?|hindou(?:e|s|es)?|sikhs?|ath[ée]es?|muslims?|christians?"
                    + "|jewish|buddhists?|hindus?)\\b"),
            // Where the applicant comes from: the whole expression, not only the country.
            rule(PersonalDetail.ORIGIN, "\\b(?:arriv[ée]e?s?|immigr[ée]e?s?|venue?s?|originaires?|n[ée]e?s?|r[ée]fugi[ée]e?s?)"
                    + " (?:au|aux|du|des|de|d'|en|à|a) (?:la |l')?" + PLACE),
            rule(PersonalDetail.ORIGIN, "\\bd'origine \\p{L}+"),
            rule(PersonalDetail.ORIGIN, "\\b(?:came|moved|immigrated|emigrated|fled) (?:here )?from " + PLACE),
            rule(PersonalDetail.ORIGIN, "\\b(?:born in|originally from) " + PLACE),
            // Marital situation of the applicant.
            rule(PersonalDetail.FAMILY_SITUATION, PERSON + " (?:divorc[ée]e?|mari[ée]e?|veuve?|veuf|s[ée]par[ée]e?|c[ée]libataire"
                    + "|divorced|married|widowed|a widow(?:er)?|separated|single)\\b"),
            rule(PersonalDetail.FAMILY_SITUATION, "\\b(?:mon|ma|notre|my|our|her|his|son|sa) (?:divorce|s[ée]paration|separation|mariage|marriage)\\b"),
            // Pregnancy.
            rule(PersonalDetail.PREGNANCY, PERSON + " enceinte\\b|\\b(?:i am|i'm|she is|she's) pregnant\\b"
                    + "|\\b(?:j'attends|elle attend|we are expecting|i am expecting) (?:un bébé|un enfant|a baby)\\b"),
            // The applicant's own age (not the animal's, nor the children's).
            rule(PersonalDetail.AGE, "\\b(?:j'ai|i am|i'm) \\d{1,3} (?:ans|years old|years)\\b"),
            // The applicant's health: the condition with the verb that attaches it to her.
            rule(PersonalDetail.HEALTH, "\\b(?:je vis avec|je souffre d'|je souffre de|je suis atteinte? d'|je suis atteinte? de"
                    + "|j'ai|elle vit avec|il vit avec|elle a|il a|elle souffre d'|elle souffre de|i live with|i suffer from|i have"
                    + "|she has|he has|she lives with|he lives with) (?:un |une |des |de la |du |an? )?(?:\\p{L}+ )?" + CONDITION
                    + "[^.,;!?\\n]*"),
            rule(PersonalDetail.HEALTH, PERSON + " (?:handicap[ée]e?|d[ée]prim[ée]e?|diab[ée]tique|disabled|depressed|diabetic)\\b"));

    /** Every apostrophe in a pattern accepts both ' and ’: letters are typed either way. */
    private static Rule rule(PersonalDetail detail, String regex) {
        return new Rule(detail, Pattern.compile(regex.replace("'", "['’]"), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
    }

    public Result redact(String text) {
        Map<PersonalDetail, Integer> removed = new EnumMap<>(PersonalDetail.class);
        if (text == null || text.isBlank()) return new Result(text, removed);
        String result = text;
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(result);
            StringBuilder replaced = new StringBuilder();
            int count = 0;
            while (matcher.find()) {
                if (matcher.group().isBlank()) continue;
                matcher.appendReplacement(replaced, Matcher.quoteReplacement(MARKER));
                count++;
            }
            matcher.appendTail(replaced);
            if (count > 0) removed.merge(rule.detail(), count, Integer::sum);
            result = replaced.toString();
        }
        return new Result(result, removed);
    }
}
