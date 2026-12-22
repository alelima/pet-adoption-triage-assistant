package org.petadoption.triage.domain;

/** Something the team must know about the analysis as a whole before relying on it. */
public enum AnalysisWarning {
    /** The agent failed: the letter and the notes were not analyzed; only the rules' part is here. */
    FREE_TEXT_NOT_ANALYZED
}
