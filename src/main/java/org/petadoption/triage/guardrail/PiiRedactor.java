package org.petadoption.triage.guardrail;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * INPUT guardrail: removes personal data from the application BEFORE it reaches the LLM
 * or the disk.
 *
 * Why code and not a prompt instruction ("don't keep personal data")? Because by the time the
 * prompt is read, the data has already left the machine (with an API provider) and is already
 * in the context. Asking nicely is not a security control; a deterministic filter at the
 * boundary is.
 *
 * Honest limitation: regexes catch formats (email, phone, postal code, numbered address), not
 * proper names or indirect descriptions ("the blue house next to the church"). It is one layer,
 * not the whole solution. Every new pattern needs a false-positive test too: a filter that
 * erases too much destroys facts the analysis needs.
 */
public final class PiiRedactor {

    public record Result(String text, List<String> found) {
        public boolean changed() { return !found.isEmpty(); }
    }

    private record Rule(String kind, Pattern pattern) {}

    private static final String STREET_WORD =
            "(?:rue|rua|avenue|avenida|av\\.|boulevard|boul\\.|chemin|ch\\.|route|travessa|alameda)";
    private static final String STREET_NAME = "[\\p{L}'’ .-]{2,40}";

    /** "123 rue King", "au 123, rue Imaginaire" (French and Portuguese order). */
    private static final String NUMBER_THEN_STREET =
            "\\b\\d{1,5}[,\\s]+" + STREET_WORD + "\\s+" + STREET_NAME;

    /** "12 Main Street" (English order: the street word comes last). */
    private static final String NUMBER_THEN_ENGLISH_STREET =
            "\\b\\d{1,5}\\s+" + STREET_NAME + "\\s(?:street|st\\.|road|rd\\.|avenue|ave\\.)\\b";

    /**
     * "rua Imaginaire, número 123", "Rua das Flores, 45, ...", "boulevard Saint-Joseph n° 1200".
     * A street word followed later by a number is not always an address ("rua calma, 4 horas",
     * "rue tranquille depuis 2019"), so the number must either carry a marker (número, nº, #...)
     * or come right after a comma and end the phrase. Without that, we would erase hours, ages
     * and years the analysis needs.
     */
    private static final String STREET_THEN_NUMBER =
            "\\b" + STREET_WORD + "\\s+" + "[\\p{L}'’ .-]{2,40}?"
                    + "(?:,?\\s*(?:número|numero|numéro|nº|n°|no\\.|#)\\s*\\d{1,5}"
                    + "|,\\s*\\d{1,5}(?=\\s*(?:[,.;)]|$)))";

    private static final List<Rule> RULES = List.of(
            new Rule("EMAIL", Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+")),
            // North American phone: 819-555-1234, (819) 555 1234, +1 819.555.1234
            new Rule("PHONE", Pattern.compile("(\\+?1[\\s.-]?)?\\(?\\d{3}\\)?[\\s.-]?\\d{3}[\\s.-]?\\d{4}")),
            // Canadian postal code: J1H 4A5
            new Rule("POSTAL_CODE", Pattern.compile("\\b[A-Za-z]\\d[A-Za-z][\\s-]?\\d[A-Za-z]\\d\\b")),
            new Rule("ADDRESS", Pattern.compile(String.join("|",
                    NUMBER_THEN_STREET, NUMBER_THEN_ENGLISH_STREET, STREET_THEN_NUMBER),
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE))
    );

    public Result redact(String input) {
        if (input == null) return new Result("", List.of());
        String text = input;
        List<String> found = new ArrayList<>();
        for (Rule rule : RULES) {
            var matcher = rule.pattern().matcher(text);
            if (matcher.find()) {
                found.add(rule.kind());
                text = matcher.replaceAll("[" + rule.kind() + " REMOVED]");
            }
        }
        return new Result(text, List.copyOf(found));
    }
}
