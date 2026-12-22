package org.petadoption.triage.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The example files with one thing changed: each mistake is refused before any rule runs. */
class AnalysisInputsTest {

    private static final Path APPLICATION = Path.of("examples/application-claire.json");
    private static final Path ANIMAL = Path.of("examples/animal-minou.json");
    private static final Path CRITERIA = Path.of("examples/criteria-refuge-a.json");

    @TempDir Path folder;
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void theExamplesAreValid() {
        assertThat(AnalysisInputs.read(json, APPLICATION, ANIMAL, CRITERIA).application().id()).isEqualTo("n01-claire-minou");
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '~', value = {
            "\"hoursAlonePerDay\": 6; \"hoursAlone\": 6; hoursAlone",
            "\"hoursAlonePerDay\": 6; \"hoursAlonePerDay\": -1; hoursAlonePerDay must be from 0 to 24",
            "\"kidsAges\": []; \"kidsAges\": [null]; kidsAges has an empty entry",
            "\"kidsAges\": []; \"kidsAges\": [-3]; kidsAges must be from",
            "\"currentPets\": []; \"currentPets\": [null]; currentPets has an empty entry",
            "\"age\": 41; \"age\": 410; applicant.age must be from",
            "\"id\": \"n01-claire-minou\"; \"id\": \"../../outside\"; The application's id must be",
            "\"id\": \"n01-claire-minou\"; \"id\": null; The application's id must be"})
    void aWrongApplicationIsRefused(String original, String replacement, String message) throws IOException {
        Path changed = change(APPLICATION, original, replacement);
        assertThatThrownBy(() -> AnalysisInputs.read(json, changed, ANIMAL, CRITERIA))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(message);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '~', value = {
            "\"MAX_HOURS_ALONE\", \"value\": 10; \"MAX_HOURS_ALONE\", \"value\": null; MAX_HOURS_ALONE needs a value",
            "\"ADOPTER_IS_ADULT\", \"value\": null; \"ADOPTER_IS_ADULT\", \"value\": 21; ADOPTER_IS_ADULT takes no value",
            "LANDLORD_PERMISSION; ADOPTER_IS_ADULT; ADOPTER_IS_ADULT is declared twice"})
    void wrongCriteriaAreRefusedWithTheReason(String original, String replacement, String message) throws IOException {
        Path changed = change(CRITERIA, original, replacement);
        assertThatThrownBy(() -> AnalysisInputs.read(json, APPLICATION, ANIMAL, changed))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(message);
    }

    @Test
    void anAnimalWithoutASpeciesIsRefused() throws IOException {
        Path changed = change(ANIMAL, "\"species\" : \"CAT\"", "\"species\" : null");
        assertThatThrownBy(() -> AnalysisInputs.read(json, APPLICATION, changed, CRITERIA)).hasMessageContaining("no species");
    }

    /** The error is logged, and a value of the application is personal data. */
    @Test
    void anErrorNamesTheFieldAndNeverTheValue() throws IOException {
        Path changed = change(APPLICATION, "\"age\": 41", "\"age\": \"quarante et un\"");
        assertThatThrownBy(() -> AnalysisInputs.read(json, changed, ANIMAL, CRITERIA))
                .hasMessageContaining("age").hasMessageNotContaining("quarante").hasNoCause();
    }

    private Path change(Path file, String original, String replacement) throws IOException {
        String content = Files.readString(file);
        assertThat(content).as("the text to change is in %s", file).contains(original);
        return Files.writeString(folder.resolve("changed.json"), content.replace(original, replacement));
    }
}
