package org.petadoption.triage.domain;

import java.util.List;

/** Something the shelter's team should look at, with the quotes that support it. */
public record AttentionPoint(AttentionCategory category, String text, List<String> quotes) {}
