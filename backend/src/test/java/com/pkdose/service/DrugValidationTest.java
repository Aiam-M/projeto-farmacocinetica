package com.pkdose.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pkdose.domain.Drug;
import com.pkdose.web.Dtos.DrugInput;
import org.junit.jupiter.api.Test;

class DrugValidationTest {
    private DrugInput in(Double f, Double ka, Double ce, Double ct, String via) {
        return new DrugInput("X", via, f, 30.0, 70.0, 10.0, 0.5, 100.0, ka, "publicado", ce, ct, null, null);
    }

    @Test
    void validDrugHasNoErrors() {
        assertThat(DrugService.validar(in(0.9, 1.2, 0.1, 1.0, "oral"))).isEmpty();
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertThat(DrugService.validar(in(1.5, 1.2, 0.1, 1.0, "oral"))).anyMatch(s -> s.startsWith("f:"));
        assertThat(DrugService.validar(in(0.0, 1.2, 0.1, 1.0, "oral"))).anyMatch(s -> s.startsWith("f:"));
        assertThat(DrugService.validar(in(0.9, -1.0, 0.1, 1.0, "oral"))).anyMatch(s -> s.startsWith("ka"));
        assertThat(DrugService.validar(in(0.9, 1.2, 1.0, 0.5, "oral"))).anyMatch(s -> s.contains("c_eficaz deve ser menor"));
        assertThat(DrugService.validar(in(0.9, 1.2, 0.1, 1.0, "iv"))).anyMatch(s -> s.startsWith("via"));
    }

    @Test
    void missingParametersMakeDrugIncomplete() {
        Drug d = new Drug();
        d.setNome("Y");
        assertThat(DrugService.faltantes(d)).contains("f", "v_ref", "cl_ref", "fe", "tfg_ref", "ka", "c_eficaz", "c_toxica");
        assertThat(DrugService.faltantes(d)).doesNotContain("peso_ref"); // padrão 70
    }
}
