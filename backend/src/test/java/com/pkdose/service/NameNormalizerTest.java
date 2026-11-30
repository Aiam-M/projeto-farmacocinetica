package com.pkdose.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NameNormalizerTest {
    @Test
    void ignoresCaseAccentsAndWhitespace() {
        String a = NameNormalizer.normalizar("Paracetamol");
        assertThat(NameNormalizer.normalizar("  paracetamol ")).isEqualTo(a);
        assertThat(NameNormalizer.normalizar("PARACETAMÓL")).isEqualTo(a);
        assertThat(NameNormalizer.normalizar("Ácido   Acetilsalicílico"))
                .isEqualTo(NameNormalizer.normalizar("acido acetilsalicilico"));
    }

    @Test
    void differentNamesStayDifferent() {
        assertThat(NameNormalizer.normalizar("Amoxicilina")).isNotEqualTo(NameNormalizer.normalizar("Ampicilina"));
    }

    @Test
    void limparCollapsesSpaces() {
        assertThat(NameNormalizer.limpar("  Ácido   Valproico ")).isEqualTo("Ácido Valproico");
    }
}
