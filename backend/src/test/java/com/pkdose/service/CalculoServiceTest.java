package com.pkdose.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pkdose.config.PkProperties;
import com.pkdose.domain.Calculo;
import com.pkdose.domain.Drug;
import com.pkdose.pk.PkClient;
import com.pkdose.repo.CalculoRepository;
import com.pkdose.web.ApiException;
import com.pkdose.web.Dtos.CalculoRequest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CalculoServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final PkProperties props = new PkProperties("http://x", 1000, 1, 48, 30, 24, 2, 300, 0, 120, 0.2, 15, List.of());
    private DrugService drugs;
    private CalculoRepository repo;
    private PkClient pk;
    private CalculoService service;

    @BeforeEach
    void setup() {
        drugs = mock(DrugService.class);
        repo = mock(CalculoRepository.class);
        pk = mock(PkClient.class);
        service = new CalculoService(drugs, repo, pk, props, mapper);
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private Drug drug(boolean completo) {
        Drug d = new Drug();
        d.setNome("Teste");
        d.setF(0.9); d.setVRef(34.0); d.setPesoRef(70.0); d.setClRef(12.0); d.setFe(0.5);
        d.setTfgRef(75.0); d.setKa(1.5); d.setCEficaz(0.01); d.setCToxica(0.5);
        d.setCompleto(completo);
        if (!completo) d.setKa(null);
        return d;
    }

    private CalculoRequest req(double peso, double idade, String sexo, double creat) {
        return new CalculoRequest(1, 25.0, peso, idade, sexo, creat, "multipla", null, null);
    }

    @Test
    void rejectsOutOfRangeWith422AndListsAllErrors() {
        assertThatThrownBy(() -> service.calcular(req(500, 200, "X", 0.0)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus().value()).isEqualTo(422);
                    assertThat(e.getDetalhes()).hasSize(4);
                });
        verifyNoInteractions(pk);
    }

    @Test
    void incompleteDrugReturns409WithMissingParams() {
        when(drugs.buscar(1)).thenReturn(drug(false));
        assertThatThrownBy(() -> service.calcular(req(70, 55, "M", 1.1)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus().value()).isEqualTo(409);
                    assertThat(e.getDetalhes()).anyMatch(s -> s.contains("ka"));
                });
        verifyNoInteractions(pk);
    }

    @Test
    void successMergesPkOutputAndSaves() throws Exception {
        when(drugs.buscar(1)).thenReturn(drug(true));
        when(pk.analisar(any())).thenReturn(mapper.readTree("""
            {"dose_unica":{"tmax":1.0},"regime":{"viavel":true,"tau_recomendado":12.0},
             "curva":[{"t":0,"c":0}],"sensibilidade":{},"justificativa":"j","avisos":["a"],"versao_modelo":"v1"}"""));
        ObjectNode out = service.calcular(req(70, 55, "M", 1.1));
        assertThat(out.path("paciente").path("tfg").asDouble()).isEqualTo(PatientModel.tfg(55, 70, 1.1, false));
        assertThat(out.path("regime").path("tau_recomendado").asDouble()).isEqualTo(12.0);
        assertThat(out.path("hipoteses").size()).isGreaterThan(3);
        assertThat(out.path("avisos").toString()).contains("a");
        assertThat(out.path("versao_modelo").asText()).isEqualTo("v1");
        verify(repo).saveAndFlush(any(Calculo.class));

        ArgumentCaptor<ObjectNode> cap = ArgumentCaptor.forClass(ObjectNode.class);
        verify(pk).analisar(cap.capture());
        assertThat(cap.getValue().path("tau_max_h").asDouble()).isEqualTo(48.0);
        assertThat(cap.getValue().has("tau_h")).isFalse();
        assertThat(cap.getValue().path("ka_1_h").asDouble()).isEqualTo(1.5);
    }

    @Test
    void lowGfrLimitsTauMaxAndWarns() throws Exception {
        when(drugs.buscar(1)).thenReturn(drug(true));
        when(pk.analisar(any())).thenReturn(mapper.readTree("""
            {"regime":{"viavel":true},"curva":[],"versao_modelo":"v1"}"""));
        // idade 90, 50 kg, creat 3.0, mulher -> TFG ~ 9.9 mL/min
        ObjectNode out = service.calcular(req(50, 90, "F", 3.0));
        ArgumentCaptor<ObjectNode> cap = ArgumentCaptor.forClass(ObjectNode.class);
        verify(pk).analisar(cap.capture());
        assertThat(cap.getValue().path("tau_max_h").asDouble()).isEqualTo(24.0);
        assertThat(out.path("avisos").toString()).contains("TFG baixa");
    }
}
