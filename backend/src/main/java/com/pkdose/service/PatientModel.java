package com.pkdose.service;

/**
 * Ajuste dos parâmetros do fármaco ao paciente (fórmulas do documento do projeto).
 *
 * TFG (Cockcroft-Gault, mL/min) = (140 − idade)·peso / (72·creatinina), × 0,85 se mulher
 * V  = V_ref · (peso / peso_ref)                    (hipótese: escala linear)
 * CL = CL_nr + CL_r_ref · (TFG / TFG_ref)           CL_r_ref = fe·CL_ref ; CL_nr = (1 − fe)·CL_ref
 * ke = CL / V ;  t½ = ln2 / ke
 */
public final class PatientModel {
    private PatientModel() {}

    public record Result(double tfg, double v, double cl, double ke, double tHalf) {}

    public static double tfg(double idade, double pesoKg, double creatininaMgDl, boolean mulher) {
        double t = (140 - idade) * pesoKg / (72 * creatininaMgDl);
        return mulher ? t * 0.85 : t;
    }

    public static Result adjust(double idade, double pesoKg, double creatininaMgDl, boolean mulher,
                                double vRef, double pesoRef, double clRef, double fe, double tfgRef) {
        double tfg = tfg(idade, pesoKg, creatininaMgDl, mulher);
        double v = vRef * (pesoKg / pesoRef);
        double clNr = (1 - fe) * clRef;
        double clRRef = fe * clRef;
        double cl = clNr + clRRef * (tfg / tfgRef);
        double ke = cl / v;
        return new Result(tfg, v, cl, ke, Math.log(2) / ke);
    }
}
