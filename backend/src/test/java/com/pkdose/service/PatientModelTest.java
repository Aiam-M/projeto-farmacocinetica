package com.pkdose.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class PatientModelTest {

    @Test
    void cockcroftGaultMale() {
        // (140-55)*70 / (72*1.1) = 75.1263
        assertThat(PatientModel.tfg(55, 70, 1.1, false)).isCloseTo(75.1263, within(1e-3));
    }

    @Test
    void cockcroftGaultFemaleIs85Percent() {
        double m = PatientModel.tfg(55, 70, 1.1, false);
        assertThat(PatientModel.tfg(55, 70, 1.1, true)).isCloseTo(0.85 * m, within(1e-9));
    }

    @Test
    void refPatientReproducesRefClearance() {
        // paciente com peso = peso_ref e TFG = TFG_ref -> CL = CL_ref e V = V_ref
        double tfgRef = PatientModel.tfg(55, 70, 1.1, false);
        var r = PatientModel.adjust(55, 70, 1.1, false, 34.0, 70.0, 12.0, 0.6, tfgRef);
        assertThat(r.cl()).isCloseTo(12.0, within(1e-9));
        assertThat(r.v()).isCloseTo(34.0, within(1e-9));
        assertThat(r.ke()).isCloseTo(12.0 / 34.0, within(1e-12));
        assertThat(r.tHalf()).isCloseTo(Math.log(2) / (12.0 / 34.0), within(1e-12));
    }

    @Test
    void volumeScalesLinearlyWithWeightAndRenalClearanceWithTfg() {
        double tfgRef = 100;
        double crRef = 100 * 72 * 1.0 / ((140 - 40) * 70.0); // creatinina que dá TFG ref p/ 40a, 70kg: não usada abaixo
        // fe=1: CL = CL_ref * TFG/TFG_ref. 40a, 70kg, creat c -> TFG = 100*70/(72c)
        var half = PatientModel.adjust(40, 70, 100.0 * 70 / (72 * 50.0), false, 30, 70, 10, 1.0, tfgRef); // TFG=50
        assertThat(half.cl()).isCloseTo(5.0, within(1e-9));
        var heavy = PatientModel.adjust(40, 140, 1.0, false, 30, 70, 10, 0.0, tfgRef); // fe=0: CL = CL_ref
        assertThat(heavy.v()).isCloseTo(60.0, within(1e-9));
        assertThat(heavy.cl()).isCloseTo(10.0, within(1e-9));
        assertThat(crRef).isPositive();
    }
}
