package org.petadoption.triage.domain;

import java.util.List;

/** A claim about the application, with the verbatim quotes from its free text that support it. */
public record Statement(String text, List<String> quotes) {}
