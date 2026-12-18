package org.petadoption.triage.domain;

import org.petadoption.triage.domain.Enums.Compat;
import org.petadoption.triage.domain.Enums.Experience;
import org.petadoption.triage.domain.Enums.Housing;
import org.petadoption.triage.domain.Enums.Species;
import org.petadoption.triage.domain.Enums.Tenure;

import java.util.List;

/**
 * The facts the applicant declared in the form. The rules read these directly: no LLM.
 *
 * A blank answer is null (or UNKNOWN), never a default. An empty list is an answer: "no children"
 * is not the same as a question left blank.
 */
public record Household(
        Housing housing,
        Tenure tenure,
        Compat landlordAllowsPets,
        Compat hasYard,
        Compat yardFenced,
        List<Integer> kidsAges,
        List<Species> currentPets,
        Integer hoursAlonePerDay,
        Experience experience) {}
