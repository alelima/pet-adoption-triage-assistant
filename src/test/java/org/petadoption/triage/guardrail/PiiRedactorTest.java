package org.petadoption.triage.guardrail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PiiRedactorTest {

    private final PiiRedactor redactor = new PiiRedactor();

    @Test
    void removesEmailPhonePostalCodeAndAddress() {
        var result = redactor.redact("Moro no 123 rue King Ouest, Sherbrooke J1H 4A5. "
                + "Liga no (819) 555-1234 ou marc.test@example.com");
        assertThat(result.text())
                .doesNotContain("123 rue King", "J1H 4A5", "555-1234", "marc.test@example.com")
                .contains("[ADDRESS REMOVED]", "[POSTAL_CODE REMOVED]", "[PHONE REMOVED]", "[EMAIL REMOVED]");
        assertThat(result.found()).containsExactlyInAnyOrder("EMAIL", "PHONE", "POSTAL_CODE", "ADDRESS");
    }

    @Test
    void keepsTheNumbersThatMatterForMatching() {
        // A false positive would be serious: we would lose profile information.
        var text = "Fico 4 horas fora, tenho 2 cães, minha filha tem 12 anos e moro num 4½ desde 2019.";
        var result = redactor.redact(text);
        assertThat(result.changed()).isFalse();
        assertThat(result.text()).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Moro na rua Imaginaire, número 123, em Magog.",       // the case that leaked in a real interview
            "J'habite rue Imaginaire, numéro 123, à Magog.",
            "Fica na Rua das Flores, 45, perto do parque.",
            "C'est au boulevard Saint-Joseph n° 1200.",
            "Avenida Paulista nº 1000",
    })
    void removesAddressesWithTheStreetNameFirst(String text) {
        var result = redactor.redact(text);
        assertThat(result.found()).containsExactly("ADDRESS");
        assertThat(result.text()).doesNotContainPattern("\\d{2,}");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Moro numa rua calma, 4 horas por dia o animal ficaria sozinho.",
            "J'habite sur une rue tranquille depuis 2019.",
            "Ma rue est calme, 2 enfants y jouent souvent.",
            "On marche sur le boulevard, 3 fois par semaine.",
    })
    void keepsStreetMentionsThatAreNotAnAddress(String text) {
        // A false positive would erase facts the analysis needs (hours, years, children).
        var result = redactor.redact(text);
        assertThat(result.changed()).isFalse();
        assertThat(result.text()).isEqualTo(text);
    }
}
