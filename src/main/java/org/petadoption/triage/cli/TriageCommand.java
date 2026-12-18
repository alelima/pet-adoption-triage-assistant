package org.petadoption.triage.cli;

import org.petadoption.triage.analysis.AnalysisMarkdown;
import org.petadoption.triage.analysis.ApplicationAnalyzer;
import org.petadoption.triage.domain.AnimalProfile;
import org.petadoption.triage.domain.Analysis;
import org.petadoption.triage.domain.Application;
import org.petadoption.triage.domain.ShelterCriteria;
import org.petadoption.triage.preparation.AnimalExtractor;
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
 *   prepare-animal --sheet S.txt [--out DIR]
 *       extracts the animal profile from a sheet with the model; writes DIR/&lt;sheet name&gt;.json
 *       (default DIR: data/animals/profiles). Run once per animal, before any triage.
 */
@Component
public class TriageCommand implements CommandLineRunner {

    static final String USAGE = """
            Usage: analyze --application A.json --animal B.json --criteria C.json [--out DIR]
                   prepare-animal --sheet S.txt [--out DIR]""";
    private static final Set<String> ANALYZE_OPTIONS = Set.of("--application", "--animal", "--criteria", "--out");
    private static final Set<String> PREPARE_OPTIONS = Set.of("--sheet", "--out");

    private final ApplicationAnalyzer analyzer;
    private final AnalysisMarkdown markdown;
    private final AnimalExtractor extractor;
    private final JsonMapper json;

    public TriageCommand(ApplicationAnalyzer analyzer, AnalysisMarkdown markdown, AnimalExtractor extractor,
                         JsonMapper json) {
        this.analyzer = analyzer;
        this.markdown = markdown;
        this.extractor = extractor;
        this.json = json;
    }

    @Override
    public void run(String... args) throws IOException {
        if (args.length == 0) {
            System.out.println(USAGE);
            return;
        }
        switch (args[0]) {
            case "analyze" -> analyze(options(List.of(args).subList(1, args.length), ANALYZE_OPTIONS));
            case "prepare-animal" -> prepareAnimal(options(List.of(args).subList(1, args.length), PREPARE_OPTIONS));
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

    private void prepareAnimal(Map<String, String> options) throws IOException {
        String sheetPath = options.get("--sheet");
        if (sheetPath == null) throw new IllegalArgumentException("Missing --sheet\n" + USAGE);
        Path sheet = Path.of(sheetPath);
        // The id comes from the file name, never from the model.
        String id = sheet.getFileName().toString().replaceFirst("\\.txt$", "");

        AnimalProfile profile = extractor.extract(id, Files.readString(sheet));

        Path out = Path.of(options.getOrDefault("--out", "data/animals/profiles"));
        Files.createDirectories(out);
        Path file = out.resolve(id + ".json");
        json.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), profile);
        System.out.println(json.writerWithDefaultPrettyPrinter().writeValueAsString(profile));
        System.out.println("Written to " + file + ". Check it before using it in a triage.");
    }

    private <T> T read(Map<String, String> options, String option, Class<T> type) {
        String path = options.get(option);
        if (path == null) throw new IllegalArgumentException("Missing " + option + "\n" + USAGE);
        return json.readValue(Path.of(path).toFile(), type);
    }

    private static Map<String, String> options(List<String> allArgs, Set<String> allowed) {
        // "--name=value" overrides configuration (e.g. --spring.ai.openai.chat.options.model=...).
        // Spring has already applied it; it is not an option of the command.
        List<String> args = allArgs.stream().filter(arg -> !(arg.startsWith("--") && arg.contains("="))).toList();
        Map<String, String> options = new HashMap<>();
        for (int index = 0; index < args.size(); index += 2) {
            String option = args.get(index);
            if (!allowed.contains(option) || index + 1 >= args.size()) {
                throw new IllegalArgumentException("Unexpected argument: " + option + "\n" + USAGE);
            }
            options.put(option, args.get(index + 1));
        }
        return options;
    }
}
