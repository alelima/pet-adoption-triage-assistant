package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.FreeTextSource;
import org.petadoption.triage.domain.MinimizedApplication;
import org.petadoption.triage.domain.PersonalDetail;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Comparator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The one place where an application is cut down to what the agent may read. Every path to the
 * model goes through here: the MCP tool, the eval, the audit log (step 5).
 *
 * - The applicant record (name, email, phone, age) is dropped.
 * - In the free text, the applicant's own name is replaced, and so is anything that looks like
 *   contact details (see {@link PiiRedactor}). Applicants sign their letters.
 * - Then details about the applicant as a person (religion, origin, family situation, pregnancy,
 *   age, health) are replaced with a marker (see {@link PersonalDetailRedactor}): they are never
 *   criteria, so the model has no reason to read them, and cannot be swayed by them.
 * - The form's facts stay: the rules have already used them, and the agent compares them with
 *   the text to find inconsistencies.
 * - The application id stays: the analysis must point back to its application. So an id must
 *   never be made from the applicant's name (the fictional eval ids are, for readability only).
 */
public final class ApplicationMinimizer {

    static final String NAME_REMOVED = "[NAME REMOVED]";
    /** Shorter name parts ("Lu", "Ng") would match inside ordinary words. */
    private static final int SHORTEST_NAME_PART = 3;

    private final PiiRedactor redactor = new PiiRedactor();
    private final PersonalDetailRedactor personalDetails = new PersonalDetailRedactor();

    public MinimizedApplication minimize(Application application) {
        String name = application.applicant() == null ? null : application.applicant().name();
        return new MinimizedApplication(application.id(), application.animalId(), application.household(),
                clean(application.motivationLetter(), name, FreeTextSource.MOTIVATION_LETTER),
                clean(application.interviewNotes(), name, FreeTextSource.INTERVIEW_NOTES));
    }

    private String clean(String text, String applicantName, FreeTextSource source) {
        return text == null ? null : redact(text, applicantName, source).text();
    }

    private PersonalDetailRedactor.Result redact(String text, String applicantName, FreeTextSource source) {
        // Contact details first: removing the name first would turn "claire@example.org" into
        // "[NAME REMOVED]@example.org", which no longer looks like an email and leaks the domain.
        return personalDetails.redact(withoutName(redactor.redact(text).text(), applicantName), source);
    }

    /** How many personal details minimization replaced, by kind: for the audit and the report, never the text. */
    public Map<PersonalDetail, Integer> personalDetailsRemoved(Application application) {
        Map<PersonalDetail, Integer> removed = new EnumMap<>(PersonalDetail.class);
        String name = application.applicant() == null ? null : application.applicant().name();
        for (FreeTextSource source : FreeTextSource.values()) {
            String text = switch (source) {
                case MOTIVATION_LETTER -> application.motivationLetter();
                case INTERVIEW_NOTES -> application.interviewNotes();
            };
            if (text == null) continue;
            redact(text, name, source).removed().forEach((detail, count) -> removed.merge(detail, count, Integer::sum));
        }
        return removed;
    }

    /** The full name first, then each part ("Claire Tremblay", then "Claire", then "Tremblay"). */
    static String withoutName(String text, String applicantName) {
        if (applicantName == null || applicantName.isBlank()) return text;
        String result = text;
        var parts = Stream.concat(Stream.of(applicantName.strip()),
                        Arrays.stream(applicantName.strip().split("[\\s-]+")))
                .filter(part -> part.length() >= SHORTEST_NAME_PART).distinct()
                .sorted(Comparator.comparingInt(String::length).reversed()).toList();
        for (String part : parts) {
            Pattern word = Pattern.compile("(?<![\\p{L}])" + Pattern.quote(part) + "(?![\\p{L}])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            result = word.matcher(result).replaceAll(NAME_REMOVED);
        }
        return result;
    }
}
