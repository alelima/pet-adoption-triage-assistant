package org.petadoption.triage.domain;

import java.util.regex.Pattern;

/**
 * Ids become file names (the analysis, the audit record), so they hold only characters that
 * cannot leave a folder: "../../x" is refused, not cleaned.
 */
public final class Identifiers {

    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,99}");

    private Identifiers() {}

    /** @param what names the id in the error, which never repeats the value */
    public static String require(String what, String id) {
        if (id == null || !VALID.matcher(id).matches()) {
            throw new IllegalArgumentException(what + " must be 1 to 100 letters without accents, digits, '.', '_' or '-', "
                    + "and start with a letter or a digit");
        }
        return id;
    }
}
