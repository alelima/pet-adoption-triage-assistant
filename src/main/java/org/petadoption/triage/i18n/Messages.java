package org.petadoption.triage.i18n;

import java.util.Locale;
import java.util.ResourceBundle;

/**
 * The text the code itself writes (criterion explanations, report headings), in the output
 * language. Carried over from pet-adoption-matcher, without Spring: the rules stay plain Java.
 */
public final class Messages {

    // Without this control, a missing bundle falls back to the JVM's default locale, not to the
    // base file: asking for "en" on a French machine would silently return French.
    private static final ResourceBundle.Control NO_JVM_FALLBACK =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private final Locale locale;
    private final ResourceBundle bundle;

    private Messages(Locale locale) {
        this.locale = locale;
        this.bundle = ResourceBundle.getBundle("i18n.messages", locale, NO_JVM_FALLBACK);
    }

    public static Messages forTag(String languageTag) {
        return new Messages(Locale.forLanguageTag(languageTag));
    }

    /** E.g. "French (Canada)": how a prompt tells the model which language to write in. */
    public String languageName() {
        return locale.getDisplayName(Locale.ENGLISH);
    }

    /**
     * String.format placeholders (%s, %d), not MessageFormat: in MessageFormat an apostrophe
     * is an escape character, and French is full of them ("l'animal").
     */
    public String get(String key, Object... args) {
        return String.format(locale, bundle.getString(key), args);
    }
}
