package org.petadoption.triage.domain;

/**
 * State of a numeric limit in the profile. Separates three situations a bare number mixes
 * up: a stated limit, a stated absence of limit, and silence in the profile.
 */
public enum LimitStatus { LIMITED, UNLIMITED, UNKNOWN }
