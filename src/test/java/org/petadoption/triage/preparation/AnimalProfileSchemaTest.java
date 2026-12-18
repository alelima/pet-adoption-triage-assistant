package org.petadoption.triage.preparation;

import org.junit.jupiter.api.Test;
import org.petadoption.triage.domain.AnimalProfile;
import org.springframework.ai.converter.BeanOutputConverter;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnimalProfileSchemaTest {

    private final List<String> schemaProperties = JsonMapper.builder().build()
            .readTree(new BeanOutputConverter<>(AnimalProfile.class).getJsonSchema())
            .get("properties").propertyNames().stream().toList();

    @Test
    void evidenceIsTheLastPropertyTheModelWrites() {
        // The model writes the JSON in schema order and can only quote values it has already
        // written. A field missing from @JsonPropertyOrder would land after "evidence" and
        // silently lose its quote.
        assertThat(schemaProperties).last().isEqualTo("evidence");
    }

    @Test
    void everyRecordFieldIsInTheSchema() {
        assertThat(schemaProperties).containsExactlyInAnyOrderElementsOf(
                Arrays.stream(AnimalProfile.class.getRecordComponents()).map(component -> component.getName()).toList());
    }
}
