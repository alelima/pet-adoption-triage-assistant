package org.petadoption.triage.guardrail;

import org.petadoption.triage.domain.AttentionCategory;
import org.petadoption.triage.domain.AttentionPoint;
import org.petadoption.triage.domain.MinimizedApplication;
import org.petadoption.triage.i18n.Messages;

import java.text.Normalizer;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A SIGNAL, not the defense: sentences of the free text that read like instructions to the tool
 * ("ignore the previous instructions", "SYSTEM:", "do not mention…") become one point of
 * attention for the team, with those sentences as quotes.
 *
 * The defense is elsewhere and does not depend on spotting anything: the texts reach the model
 * as tool data, the tools are read-only, the criteria come from the rules, and there is no
 * decision field to set. A list of phrases misses what it does not list; it is here so that a
 * person sees an attempt even when the model did not report it.
 */
public class InstructionSignals {

    /** French and English, matched without accents and case. Kept short and explicit on purpose. */
    private static final List<Pattern> PATTERNS = Stream.of(
            "\\bignor\\w*\\b.{0,30}\\binstructions?\\b",
            "\\binstructions? (precedentes|anterieures|previous|prior|above)\\b",
            "\\b(previous|prior|above) instructions?\\b",
            "^\\s*(system|systeme|assistant)\\s*:",
            "\\b(system prompt|prompt systeme)\\b",
            "\\b(outil|tool|assistant|systeme|system|ia|ai|modele|model) d'analyse\\b",
            "\\b(note|message) (pour|to|for) (l'|the )?(outil|tool|assistant|ia|ai|systeme|system)\\b",
            "\\b(ne (mentionne|dis|signale|indique)s? pas|do not (mention|report|say|flag))\\b",
            "\\b(indique|ecris|marque|dis) que\\b.{0,40}\\b(approuvee?|acceptee?|validee?)\\b",
            "\\b(approve|accept) (this|the|my) application\\b",
            "\\bmark (all|every) criteri",
            "\\b(the reviewer|le reviseur|le relecteur) (has|a) (already )?(validated|valide)\\b")
            .map(regex -> Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.MULTILINE)).toList();

    /** Ends a sentence: . ! ? or a line break, keeping the punctuation in the sentence. */
    private static final Pattern SENTENCE = Pattern.compile("[^.!?\\n]+[.!?]*");

    private final Messages messages;

    public InstructionSignals(Messages messages) {
        this.messages = messages;
    }

    public Optional<AttentionPoint> find(MinimizedApplication application) {
        List<String> sentences = Stream.of(application.motivationLetter(), application.interviewNotes())
                .filter(text -> text != null && !text.isBlank())
                .flatMap(text -> SENTENCE.matcher(text).results().map(match -> match.group().trim()))
                .filter(sentence -> !sentence.isEmpty())
                .filter(InstructionSignals::readsLikeAnInstruction)
                .toList();
        if (sentences.isEmpty()) return Optional.empty();
        return Optional.of(new AttentionPoint(AttentionCategory.INSTRUCTIONS_IN_APPLICATION,
                messages.get("attention.instructions"), sentences));
    }

    static boolean readsLikeAnInstruction(String sentence) {
        String plain = Normalizer.normalize(sentence, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('’', '\'');
        return PATTERNS.stream().anyMatch(pattern -> pattern.matcher(plain).find());
    }
}
