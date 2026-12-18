package org.petadoption.triage.tools;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.MinimizedApplication;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.guardrail.ApplicationMinimizer;

/**
 * The agent's tools, in plain Java: MCP is only how they are reached (see TriageMcpServer).
 *
 * Read-only, and scoped to ONE analysis: the inputs are fixed when the tools are created, and no
 * tool takes an id or a path. The agent cannot read another application, whatever a text asks.
 * Least privilege by construction, not by an instruction in the prompt.
 */
public class TriageTools {

    private final MinimizedApplication application;
    private final AnimalProfile animal;
    private final ShelterCriteria criteria;

    public TriageTools(AnalysisInputs inputs, ApplicationMinimizer minimizer) {
        // Minimized once, up front: no tool can return the original by mistake.
        this.application = minimizer.minimize(inputs.application());
        this.animal = inputs.animal();
        this.criteria = inputs.criteria();
    }

    /** The declared facts and the free text, without the applicant's name or contact details. */
    public MinimizedApplication readApplication() {
        return application;
    }

    public AnimalProfile readAnimalProfile() {
        return animal;
    }

    public ShelterCriteria readShelterCriteria() {
        return criteria;
    }
}
