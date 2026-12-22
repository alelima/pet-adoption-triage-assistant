package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.FreeTextSource;
import org.petadoption.triage.domain.PersonalDetail;

import java.util.ArrayList;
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
 * Words that can also describe an animal (ill, 8 years old, separated) are only replaced next to
 * the applicant, and who that is depends on the text: "je" in the letter, "elle" or "il" in the
 * notes (see {@link FreeTextSource}). So "elle est diabétique" stays in a letter, where it is the
 * cat, and goes in the notes. There it may be the cat too: the animal's profile has that fact, so
 * losing it costs less than letting the applicant's health through.
 *
 * Left in on purpose, because the shelter needs them: who lives in the home ("mon mari et moi",
 * the children's ages), allergies, being retired. A list misses what it does not list; the
 * agent's prompt is the second layer.
 */
public class PersonalDetailRedactor {

    public static final String MARKER = "[PERSONAL DETAIL REMOVED]";

    public record Result(String text, Map<PersonalDetail, Integer> removed) {

        public int total() {
            return removed.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    private record Rule(PersonalDetail detail, Pattern pattern) {}

    /** How a text refers to the applicant: "je suis", "j'ai", "ma"; or "elle est", "elle a", "sa". */
    private record Applicant(String is, String has, String verbSubject, String object, String possessive) {}

    private static final Applicant FIRST_PERSON = new Applicant(
            "(?:je suis|j'suis|j'étais|je me sens|i am|i'm|i was)",
            "(?:j'ai|j'avais|j'aurai|i have|i've|i had)",
            "(?:je|j'|i) ?", "m'",
            "(?:mon|ma|mes|notre|my|our)");

    private static final String THIRD = "(?:elle|il|she|he|madame|monsieur|(?:la|le) candidate?|la dame|the applicant"
            + "|\\[NAME REMOVED\\])";
    /** Notes also quote the applicant, so the first person counts there too. */
    private static final Applicant FIRST_OR_THIRD_PERSON = new Applicant(
            "(?:" + FIRST_PERSON.is + "|" + THIRD + " (?:est|était|se sent|is|was)|she's|he's)",
            "(?:" + FIRST_PERSON.has + "|" + THIRD + " (?:a|avait|aura|has|had))",
            "(?:" + FIRST_PERSON.verbSubject + "|" + THIRD + " )", "(?:m'|lui )",
            "(?:" + FIRST_PERSON.possessive + "|son|sa|ses|her|his)");

    /** An article goes with the word ("la mosquée"); the preposition before it stays ("je vais à …"). */
    private static final String ARTICLE = "(?:la |le |l'|les |une |un |the |a |an )?";
    /** "je suis maintenant divorcée", "I am recently widowed". */
    private static final String ADVERB = "(?:(?:\\p{L}+ment|maintenant|aujourd'hui|encore|toujours|très|now|\\p{L}+ly|very|also|aussi) )?";
    /** A place name: capitalized words, case-sensitive even inside a case-insensitive pattern. */
    private static final String PLACE = "(?-i:\\p{Lu}[\\p{L}'-]*(?: \\p{Lu}[\\p{L}'-]*)*)";
    /** Moving from one of these is a move, not an origin. */
    private static final String NOT_A_LOCAL_MOVE = "(?!(?:le |la )?(?:Montr[ée]al|Laval|Gatineau|Sherbrooke|Trois-Rivi[èe]res"
            + "|Longueuil|L[ée]vis|Saguenay|Rimouski|Drummondville|Qu[ée]bec City|Plateau)\\b)";
    private static final String NOT_AN_ANIMAL = "(?<!\\b(?:chien|chienne|chat|chatte|lapin|lapine|chiot|chaton|dog|cat|rabbit|puppy|kitten) )";
    private static final String NATIONALITY = "(?:alg[ée]rien|marocain|tunisien|[ée]gyptien|libanais|syrien|irakien|iranien|afghan"
            + "|ha[ïi]tien|fran[çc]ais|belge|suisse|italien|portugais|espagnol|grec|allemand|anglais|irlandais|mexicain|colombien"
            + "|br[ée]silien|p[ée]ruvien|chilien|argentin|v[ée]n[ée]zu[ée]lien|cubain|chinois|japonais|cor[ée]en|vietnamien|cambodgien"
            + "|philippin|indien|pakistanais|bangladais|turc|russe|ukrainien|polonais|roumain|bulgare|hongrois|s[ée]n[ée]galais"
            + "|camerounais|congolais|ivoirien|malien|b[ée]ninois|togolais|burundais|rwandais|nig[ée]rian|[ée]thiopien|am[ée]ricain"
            + "|africain|asiatique|arabe|berb[èe]re|kabyle|autochtone|innue?|m[ée]tis|latino)(?:ne|se|te|e)?s?"
            + "|(?:algerian|moroccan|tunisian|egyptian|lebanese|syrian|iraqi|iranian|afghan|haitian|french|belgian|swiss|italian"
            + "|portuguese|spanish|greek|german|english|irish|mexican|colombian|brazilian|peruvian|chilean|venezuelan|cuban"
            + "|chinese|japanese|korean|vietnamese|cambodian|filipin[oa]|indian|pakistani|turkish|russian|ukrainian|polish"
            + "|romanian|senegalese|cameroonian|congolese|ivorian|nigerian|ethiopian|american|african|asian|arab|indigenous)";
    private static final String NUMBER = "(?:\\d{1,3}|(?:seize|dix-sept|dix-huit|dix-neuf|vingt|trente|quarante|cinquante|soixante"
            + "|quatre-vingts?|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty)(?:[- ](?:et[- ])?\\p{L}+)??)";
    private static final String CONDITION = "(?:troubles?|maladies?|handicaps?|diagnosti(?:c|cs|s)|d[ée]pression|cancers?|diab[èe]te"
            + "|scl[ée]rose|[ée]pilepsie|autisme|bipolarit[ée]|arthrite|arthrose|asthme|fibromyalgie|migraines?|parkinson|vih"
            + "|hypertension|tension art[ée]rielle|haute pression|insuffisance|surdit[ée]|c[ée]cit[ée]|phobies?|crises?|attaques? de panique"
            + "|tdah|tsa|burn-?out|[ée]puisement professionnel|anxi[ée]t[ée]|d[ée]ficience|chimio(?:th[ée]rapie)?|dialyse"
            + "|(?:stress|choc) post-traumatique|probl[èe]mes? (?:de santé|cardiaques?|de c(?:œ|oe)ur|de dos)|douleurs? chroniques?"
            + "|disorders?|diseases?|disabilit(?:y|ies)|illness(?:es)?|depression|anxiety(?: disorders?)?|diabetes|epilepsy|autism|arthritis|asthma"
            + "|fibromyalgia|ptsd|adhd|chemo(?:therapy)?|dialysis|multiple sclerosis|chronic pain|panic attacks?|high blood pressure|(?:health|heart|back) (?:condition|problem)s?)";
    /** "Mon trouble bipolaire": the adjective says as much as the noun. */
    private static final String CONDITION_ADJECTIVE = "(?: (?:anxieux|bipolaire|majeure?|chroniques?|d[ée]pressi(?:f|ve)|alimentaires?"
            + "|obsessionnel(?:le)?|mentale?s?|cardiaques?|auto-?immune|inflammatoires?|r[ée]nale?|visuel(?:le)?|auditi(?:f|ve)|motrice?"
            + "|psychologique|psychiatrique|neurologique|g[ée]n[ée]tique|respiratoire|digesti(?:f|ve)))*";
    /** Up to the end of the clause, but not past "mais" or "et": what follows may matter for the animal. */
    private static final String REST_OF_CLAUSE = "(?:(?! (?:mais|et|donc|car|but|and|so|because) )[^.,;:!?\\n])*";
    /** "J'ai connu le cancer de mon chat": whose it is comes after. */
    private static final String NOT_THE_ANIMALS = "(?! (?:de |chez )(?:mon|ma|mes|notre|nos|son|sa)\\b)";
    /** Up to three words, none of them an animal or the care given to one ("j'ai soigné le diabète de mon chat"). */
    private static final String WORDS_BETWEEN = "(?:(?!(?:chien|chat|lapin|animal|animaux|soign|g[ée]r|trait|accompagn|dog|cat|rabbit|pet"
            + "|treat|manag|car))\\p{L}+(?: |')){0,3}?";

    private static final Map<FreeTextSource, List<Rule>> RULES = new EnumMap<>(Map.of(
            FreeTextSource.MOTIVATION_LETTER, rules(FIRST_PERSON),
            FreeTextSource.INTERVIEW_NOTES, rules(FIRST_OR_THIRD_PERSON)));

    private static List<Rule> rules(Applicant applicant) {
        List<Rule> rules = new ArrayList<>();
        // Places and practices of worship, and the faiths themselves. "Prière de", "je vous prie de" are politeness.
        add(rules, PersonalDetail.RELIGION,
                "\\b" + ARTICLE + "(?:mosqu[ée]es?|[ée]glises?|synagogues?|temples?|gurdwara|paroisses?|messes?|pri[èe]res?(?! de)"
                        + "|ramadan|car[êe]me|aïd|(?-i:A[ïi]d)(?= (?:el|al|ul)\\b)|yom kippour|kippour|pessa'?h|hanoukk?a|diwali|shabbat|sabbath?|kash?rout|kashrut|je[ûu]ne(?: du)?(?: ramadan)?|hijab|kippa"
                        + "|coran|bible|islam|juda[ïi]sme|christianisme|catholicisme|bouddhisme|hindouisme|religions?|(?<!bonne )foi(?! de)"
                        + "|mosques?|churche?s?|prayers?|quran|koran|christianity|judaism|buddhism|hinduism|eid|(?-i:Lent)|passover|(?<!good )faith)\\b",
                "\\b(?:devout |practi[cs]ing )?(?:musulman(?:e|s|es)?|chr[ée]tien(?:ne|s|nes)?|catholiques?|protestant(?:e|s|es)?|[ée]vang[ée]liques?"
                        + "|juif|juive|juifs|juives|bouddhistes?|hindou(?:e|s|es)?|sikhs?|ath[ée]es?|agnostiques?|croyant(?:e|s|es)?"
                        + "|pratiquant(?:e|s|es)?|religieu(?:x|se|ses)|t[ée]moins? de j[ée]hovah|muslims?|christians?|catholics?"
                        + "|protestants?|jewish|buddhists?|hindus?|atheists?|religious|jehovah's witness(?:es)?)(?: (?:pratiquant|d[ée]vot|observant|croyant)(?:e|s|es)?)?\\b",
                "\\b(?:porter? (?:le|un|mon|son) voile|je prie|(?:elle|il) prie|pour prier|i pray|(?:she|he) prays|to pray"
                        + "|(?:sunday|attend|to) mass|halal|casher|kosher)\\b");
        // Where the applicant comes from: the whole expression, not only the country.
        add(rules, PersonalDetail.ORIGIN,
                NOT_AN_ANIMAL + "\\b(?:arriv[ée]e?s?|d[ée]barqu[ée]e?s?|immigr[ée]e?s?|[ée]migr[ée]e?s?|venue?s?|originaires?)"
                        + " (?:ici )?(?:(?:au|aux|du|des|en) |(?:de |d'|à |a )" + NOT_A_LOCAL_MOVE + ")(?:la |l')?" + PLACE,
                "\\b(?:viens|vient|venons) (?:du |des |de la |de l'|(?:de |d')" + NOT_A_LOCAL_MOVE + ")" + PLACE,
                "(?:" + applicant.is + " |(?:être|étant) |(?<=^|[.!?] ))n[ée]e? (?:au|aux|en|à|a) (?:la |l')?" + PLACE,
                "\\b(?:grandi|v[ée]cu mon enfance|pass[ée] mon enfance) (?:(?:au|aux|en) |(?:à |a )" + NOT_A_LOCAL_MOVE + ")" + PLACE,
                "\\b(?:quitt[ée]|fui) (?:le |la |l'|les )" + NOT_A_LOCAL_MOVE + PLACE,
                "\\bd'origine " + NATIONALITY + "\\b",
                "\\b(?:mes|ses|nos) (?:origines|racines)(?: \\p{L}+(?:ais|aise|ien|ienne|ain|aine|ois|oise)e?s?)?\\b"
                        + "|\\b(?:my|her|his) (?:\\p{L}+ )?(?:origins|roots|heritage)\\b",
                applicant.is + " " + ADVERB + "(?:une? |an? )?" + NATIONALITY + "\\b",
                "\\b(?:mon|son|notre) pays(?: (?:natal|d'origine|de naissance))?\\b|\\b(?:my|her|his) (?:home|native|birth) country\\b",
                "\\b(?:" + ARTICLE + "(?:immigrante?s?(?: r[ée]cente?s?)?(?: (?:du |des |de |d'|de la )" + PLACE + ")?|immigration|r[ée]fugi[ée]e?s?(?! (?:dans|sous|chez|derri[èe]re))|nouve(?:l|lle|aux) arrivante?s?"
                        + "|r[ée]sidente?s? permanente?s?|r[ée]sidence permanente|demandeu(?:r|se) d'asile|citoyennet[ée]"
                        + "|immigrants?|refugees?|newcomers?|permanent residen(?:t|ts|ce|cy)|asylum seekers?|citizenship))\\b",
                "\\b(?:came|moved|immigrated|emigrated|fled) (?:here |to canada |to quebec )?from " + NOT_A_LOCAL_MOVE + PLACE,
                "\\b(?:immigrated|emigrated|came) to " + PLACE + "|\\bfled " + PLACE,
                "\\b(?:originally|i'm|i am|i come|(?:she|he) (?:is|comes)) from " + NOT_A_LOCAL_MOVE + PLACE,
                "\\bborn (?:and raised )?in " + PLACE + "|\\bgrew up in " + NOT_A_LOCAL_MOVE + PLACE);
        // Marital situation of the applicant. "Séparée" alone may be a room, "la séparation" the animal's anxiety.
        add(rules, PersonalDetail.FAMILY_SITUATION,
                "\\b(?:" + applicant.possessive + " |" + ARTICLE + ")divorces?\\b",
                "(?:" + applicant.is + " " + ADVERB + ")?\\b(?:divorc[ée]e?s?|(?:re)?mari[ée]e?s?|veuve?s?|veufs?|c[ée]libataires?|fianc[ée]e?s?"
                        + "|monoparentale?s?|en instance de divorce|en union libre|en union de fait|en couple|conjointe?s? de fait"
                        + "|divorced|married|(?:a )?widow(?:er|ed)?|engaged to|common-law)\\b",
                applicant.is + " " + ADVERB + "(?:s[ée]par[ée]e?|separated|single)\\b",
                "\\b(?:me suis|s'est|(?:nous )?(?:sommes|soyons|[ée]tions)|on s'est) (?:r[ée]cemment )?s[ée]par[ée]e?s?\\b|\\bsingle (?:mother|mom|father|dad|parent|woman|man)\\b",
                "\\b" + applicant.possessive + " (?:r[ée]cente? )?(?:s[ée]paration|separation|mariage|marriage|rupture|breakup|veuvage)\\b",
                "\\b" + applicant.possessive + " (?:mari|[ée]poux|[ée]pouse|femme|conjointe?|husband|wife|partner|spouse)"
                        + " (?:est |a été )?(?:d[ée]c[ée]d[ée]e?|morte?|nous a quitt[ée]s|passed away|died)\\b",
                "\\b(?:d[ée]c[èe]s|mort|death|loss) (?:de |of )" + applicant.possessive + " (?:mari|[ée]poux|[ée]pouse|femme|conjointe?|husband|wife|partner|spouse)\\b",
                "\\b(?:perdu|lost) " + applicant.possessive + " (?:mari|[ée]poux|[ée]pouse|femme|conjointe?|husband|wife|partner|spouse)\\b",
                "\\b(?:me|se|nous) (?:re)?marier\\b|\\b(?:me|se|nous) s[ée]parer de " + applicant.possessive + "\\b",
                "\\b" + applicant.possessive + " (?:mari|[ée]poux|[ée]pouse|femme|conjointe?|husband|wife|partner|spouse)"
                        + " (?:m'a |l'a |a |has )?(?:quitt[ée]e?|left)\\b",
                "\\b" + applicant.possessive + " ex(?:-(?:mari|conjointe?|femme|[ée]pouse|[ée]poux|husband|wife|partner))?\\b");
        // Pregnancy. "Enceinte" alone may be a fenced enclosure.
        add(rules, PersonalDetail.PREGNANCY,
                applicant.is + " " + ADVERB + "(?:enceinte|pregnant)\\b",
                "\\b(?:(?:femme|conjointe|blonde|compagne|[ée]pouse) est|tomb[ée]e|[ée]tant) enceinte\\b|\\benceinte de \\p{L}+ (?:mois|semaines)\\b"
                        + "|\\benceinte de \\d+ (?:mois|semaines)\\b|\\b(?:wife|partner|girlfriend) is pregnant\\b|\\b(?:weeks|months) pregnant\\b",
                "\\b(?:j'attends|(?:elle|il|on) attend|nous attendons|attendons|attendent|expecting) (?:un|une|notre|mon|son|leur|des|a|our|my|her|their)"
                        + " (?:\\p{L}+ )?(?:b[ée]b[ée]s?|enfants?|jumeaux|baby|child|twins)\\b",
                "\\b" + applicant.possessive + " (?:\\p{L}+ )?(?:grossesse|pregnancy|accouchement|due date)\\b",
                "\\b(?:cong[ée] de maternit[ée]|cong[ée] parental|maternity leave|parental leave|accoucher(?:ai|a)?|futurs? (?:mamans?|parents?)|mother-to-be|expectant)\\b",
                "\\bfamille (?:va )?s'agrandi(?:t|r|ra)\\b|\\b(?:growing|expanding) family\\b|\\bventre (?:rond|grossit|s'arrondit)\\b"
                        + "|\\ben attente d'une? (?:b[ée]b[ée]|nouveau-n[ée]|enfant|naissance)\\b|\\bfuture? (?:b[ée]b[ée]|naissance)\\b"
                        + "|\\bdevenir (?:maman|m[èe]re|papa|p[èe]re|parents?)\\b|\\b(?:become|becoming|as|be) a (?:new )?(?:mother|mom|father|dad|parent)\\b(?! (?:to|of) )",
                "\\b(?:b[ée]b[ée]|enfant) (?:qui )?(?:arrive|arrivera|na[îi]tra|est pr[ée]vu|est attendu)\\b|\\bbaby (?:is )?(?:due|on the way)\\b"
                        + "|\\bnaissance (?:pr[ée]vue|de (?:mon|notre|son|leur) (?:\\p{L}+ )?(?:b[ée]b[ée]|enfant))\\b");
        // The applicant's own age (not the animal's, nor the children's). "J'ai 10 ans d'expérience" is not an age.
        add(rules, PersonalDetail.AGE,
                applicant.has + " " + ADVERB + "(?:environ |presque |bient[ôo]t )?" + NUMBER + " ans\\b(?! d'| de | que )",
                "\\b(?:d'avoir|f[êe]t[ée]r?|c[ée]l[ée]br[ée]r?) (?:mes |ses )?" + NUMBER + " ans\\b(?! d'| de )|\\bmes " + NUMBER + " ans\\b(?! d'| de )",
                "(?:" + applicant.is + " |(?<=^|[.!?] ))[âa]g[ée]e? de " + NUMBER + " ans\\b",
                "\\b(?:femme|homme|dame|monsieur|candidate?|personne) (?:[âa]g[ée]e? )?de " + NUMBER + " ans\\b",
                "\\bà " + NUMBER + " ans(?=,? (?:je |j'))",
                "\\bdans la (?:jeune |fin )?(?:vingtaine|trentaine|quarantaine|cinquantaine|soixantaine)\\b"
                        + "|\\b(?:vingtaine|trentaine|quarantaine|cinquantaine|soixantaine) (?:avanc[ée]e|pass[ée]e|entam[ée]e)\\b",
                "\\b(?:quadrag[ée]naire|quinquag[ée]naire|sexag[ée]naire|septuag[ée]naire|octog[ée]naire|trentenaire)s?\\b"
                        + "|\\b(?:mon|my) (?:grand )?(?:[âa]ge|age)\\b|\\bpersonne (?:a[îi]n[ée]e|[âa]g[ée]e)\\b|\\bsenior citizen\\b"
                        + "|\\b(?:vieux monsieur|vieil homme|vieille (?:dame|femme)|(?:elderly|old|older) (?:man|woman|lady|gentleman|person))\\b",
                applicant.is + " " + ADVERB + "(?:a )?" + NUMBER + "(?:[- ]years?[- ]old\\b|(?=[,.]| and ))",
                "\\b(?:just turned|turning|turned|turn) " + NUMBER + "\\b|\\b" + NUMBER + "[- ]year[- ]old (?:woman|man|applicant|retiree|student|professional)\\b",
                "\\bin (?:my|her|his) (?:early |mid-?|late )? ?(?:twenties|thirties|forties|fifties|sixties|seventies|eighties|\\d0s)\\b");
        // The applicant's health: the condition with the verb or the possessive that attaches it to her.
        add(rules, PersonalDetail.HEALTH,
                "\\b(?:" + applicant.has + "|" + applicant.is + "|" + applicant.verbSubject + "(?:vis|vit|souffre|souffrais|souffrait|combats|combat"
                        + "|me remets|se remet|compose|live|lives|living|suffer|suffers|manage|manages)) " + WORDS_BETWEEN + CONDITION + "\\b" + NOT_THE_ANIMALS + REST_OF_CLAUSE,
                "\\b" + applicant.possessive + " (?:propre |chronic |own )?" + CONDITION + "\\b(?: (?:de l'|de la |du |de |d')\\p{L}+)?" + CONDITION_ADJECTIVE,
                "\\bcrises? d'angoisse\\b|\\b" + applicant.verbSubject + "(?:prends?|prenait|suis|suit|take|takes) (?:un |une |des |mes |ses |my |her |his )?"
                        + "(?:anti\\p{L}+|m[ée]dicaments?|m[ée]dication|traitements?|th[ée]rapie|medications?)\\b" + REST_OF_CLAUSE,
                "(?:\\b" + applicant.object + "a|" + applicant.has + " (?:[ée]t[ée]|been)|" + applicant.is + ") diagnos(?:tiqu[ée]e?|ed)\\b" + REST_OF_CLAUSE,
                applicant.is + " " + ADVERB + "(?:handicap[ée]e?|d[ée]prim[ée]e?|d[ée]pressi(?:f|ve)|diab[ée]tique|[ée]pileptique|asthmatique"
                        + "|autiste|bipolaire|malade|sourde?|aveugle|malvoyante?|malentendante?|à mobilit[ée] r[ée]duite"
                        + "|disabled|depressed|diabetic|epileptic|asthmatic|autistic|bipolar|ill|sick|deaf|blind)\\b",
                "\\b(?:en r[ée]mission|in remission)\\b" + REST_OF_CLAUSE,
                "\\b(?:en )?(?:fauteuil|chaise) roulante?\\b|\\b(?:in |use |using )?(?:a )?wheelchair\\b|\\bmobilit[ée] r[ée]duite\\b"
                        + "|\\b(?:cong[ée] de maladie|arr[êe]t maladie|cong[ée] d'invalidit[ée]|sick leave|disability leave)\\b");
        return List.copyOf(rules);
    }

    private static void add(List<Rule> rules, PersonalDetail detail, String... regexes) {
        for (String regex : regexes) {
            // Every apostrophe accepts both ' and ’: letters are typed either way.
            // UNICODE_CHARACTER_CLASS: without it \b does not see é as a letter, and "divorcé" is missed.
            rules.add(new Rule(detail, Pattern.compile(regex.replace("'", "['’]"),
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS)));
        }
    }

    public Result redact(String text, FreeTextSource source) {
        Map<PersonalDetail, Integer> removed = new EnumMap<>(PersonalDetail.class);
        if (text == null || text.isBlank()) return new Result(text, removed);
        String result = text;
        for (Rule rule : RULES.get(source)) {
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
