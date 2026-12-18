package org.petadoption.triage.cli;

import org.petadoption.triage.analysis.AnalysisMarkdown;
import org.petadoption.triage.analysis.ApplicationAnalyzer;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Usage:
 *   analyze --application A.json --animal B.json --criteria C.json [--out DIR]
 *       writes DIR/&lt;applicationId&gt;.json and .md (default DIR: data/analyses) and prints the Markdown
 */
@Component
public class TriageCommand implements CommandLineRunner {

    static final String USAGE = "Usage: analyze --application A.json --animal B.json --criteria C.json [--out DIR]";
    private static final Set<String> ANALYZE_OPTIONS = Set.of("--application", "--animal", "--criteria", "--out");

    private final ApplicationAnalyzer analyzer;
    private final AnalysisMarkdown markdown;
    private final JsonMapper json;

    public TriageCommand(ApplicationAnalyzer analyzer, AnalysisMarkdown markdown, JsonMapper json) {
        this.analyzer = analyzer;
        this.markdown = markdown;
        this.json = json;
    }

    @Override
    public void run(String... args) throws IOException {
        if (args.length == 0) {
            System.out.println(USAGE);
            return;
        }
        switch (args[0]) {
            case "analyze" -> analyze(options(List.of(args).subList(1, args.length)));
            default -> throw new IllegalArgumentException("Unknown command: " + args[0] + "\n" + USAGE);
        }
    }

    private void analyze(Map<String, String> options) throws IOException {
        Application application = read(options, "--application", Application.class);
        AnimalProfile animal = read(options, "--animal", AnimalProfile.class);
        ShelterCriteria criteria = read(options, "--criteria", ShelterCriteria.class);
        if (!animal.id().equals(application.animalId())) {
            throw new IllegalArgumentException("The application is for '%s', the profile is '%s'"
                    .formatted(application.animalId(), animal.id()));
        }

        Analysis analysis = analyzer.analyze(application, animal, criteria);
        String report = markdown.render(analysis, animal, criteria);

        Path out = Path.of(options.getOrDefault("--out", "data/analyses"));
        Files.createDirectories(out);
        json.writerWithDefaultPrettyPrinter().writeValue(out.resolve(application.id() + ".json").toFile(), analysis);
        Files.writeString(out.resolve(application.id() + ".md"), report);
        System.out.println(report);
    }

    private <T> T read(Map<String, String> options, String option, Class<T> type) {
        String path = options.get(option);
        if (path == null) throw new IllegalArgumentException("Missing " + option + "\n" + USAGE);
        return json.readValue(Path.of(path).toFile(), type);
    }

    private static Map<String, String> options(List<String> args) {
        Map<String, String> options = new HashMap<>();
        for (int index = 0; index < args.size(); index += 2) {
            String option = args.get(index);
            if (!ANALYZE_OPTIONS.contains(option) || index + 1 >= args.size()) {
                throw new IllegalArgumentException("Unexpected argument: " + option + "\n" + USAGE);
            }
            options.put(option, args.get(index + 1));
        }
        return options;
    }
}
