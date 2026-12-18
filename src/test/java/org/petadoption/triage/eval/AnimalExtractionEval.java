package org.petadoption.triage.eval;

import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.guardrail.EvidenceCoherence;
import org.petadoption.triage.guardrail.ProfileConsistency;
import org.petadoption.triage.preparation.AnimalExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Animal sheet → AnimalProfile, for prepare-animal. Cases: src/test/resources/eval/animal-extraction
 * (expected values); the sheets are the ones prepare-animal reads, in data/animals/raw.
 *
 *   mvn -Peval test -Dtest=AnimalExtractionEval [-Deval.repeat=N] [-Deval.cases=minou,rocky]
 */
@SpringBootTest
class AnimalExtractionEval extends ExtractionEval<AnimalProfile> {

    private static final Path SHEETS = Path.of("data/animals/raw");

    @Autowired AnimalExtractor extractor;

    @Override
    protected String name() {
        return "animal";
    }

    @Override
    protected String configurationPrefix() {
        return "triage.animal-extractor";
    }

    @Override
    protected Path casesDirectory() {
        return Path.of("src/test/resources/eval/animal-extraction");
    }

    @Override
    protected Class<AnimalProfile> profileType() {
        return AnimalProfile.class;
    }

    @Override
    protected Extraction<AnimalProfile> extract(String caseId) throws IOException {
        // The extractor already keeps only the quotes found in the sheet.
        AnimalProfile profile = extractor.extract(caseId, Files.readString(SHEETS.resolve(caseId + ".txt")));
        return new Extraction<>(profile, profile.evidence(),
                Stream.concat(EvidenceCoherence.check(profile, profile.evidence()).stream(),
                        ProfileConsistency.check(profile).stream()).toList());
    }
}
