package org.petadoption.triage.audit;

import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.guardrail.ApplicationMinimizer;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Writes one audit record per analysis, as JSON, in a folder kept out of git (data/audit by
 * default). Folder and files are owner-only. Records are never deleted by the application:
 * keeping or erasing them is the shelter's retention decision.
 */
public class AuditLog {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private final Path folder;
    private final String modelServer;
    private final JsonMapper json;
    private final ApplicationMinimizer minimizer = new ApplicationMinimizer();

    /** @param modelServer the OpenAI-compatible base URL the model calls go to */
    public AuditLog(Path folder, String modelServer, JsonMapper json) {
        this.folder = folder;
        this.modelServer = modelServer;
        this.json = json;
    }

    /** Records one finished analysis with what its trail collected. */
    public Path write(AuditTrail trail, Application application, AnimalProfile animal, ShelterCriteria criteria,
                      Analysis analysis) throws IOException {
        return write(new AuditRecord(Instant.now(), application.id(), animal.id(), criteria.shelterId(), analysis.analyzer(),
                modelServer, minimizer.minimize(application), minimizer.personalDetailsRemoved(application),
                trail.toolsCalled(), trail.modelCalls(), trail.agentFailure(), analysis));
    }

    Path write(AuditRecord record) throws IOException {
        if (!Files.isDirectory(folder)) {
            Files.createDirectories(folder, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        }
        Path file = folder.resolve(FILE_TIME.format(record.timestamp()) + "-" + record.applicationId() + ".json");
        Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        json.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), record);
        return file;
    }
}
