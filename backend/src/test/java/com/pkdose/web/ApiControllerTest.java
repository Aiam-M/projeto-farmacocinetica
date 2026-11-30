package com.pkdose.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pkdose.service.CalculoService;
import com.pkdose.service.DrugImportService;
import com.pkdose.service.DrugService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({DrugController.class, CalculoController.class})
@Import(GlobalExceptionHandler.class)
class ApiControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean DrugService drugs;
    @MockitoBean DrugImportService importer;
    @MockitoBean CalculoService calculos;

    @Test
    void calculoWithMissingFieldsIs422() throws Exception {
        mvc.perform(post("/api/calculos").contentType(MediaType.APPLICATION_JSON).content("{\"dose_mg\": 10}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detalhes").isNotEmpty());
    }

    @Test
    void malformedJsonIs400() throws Exception {
        mvc.perform(post("/api/calculos").contentType(MediaType.APPLICATION_JSON).content("{nope"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateDrugNameIs409() throws Exception {
        when(drugs.criar(any(), any())).thenThrow(
                ApiException.conflict("Já existe", List.of("use o existente"), Map.of("drug_id_existente", 3)));
        mvc.perform(post("/api/drugs").contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Paracetamol\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.extra.drug_id_existente").value(3));
    }

    @Test
    void drugWithoutNameIs422() throws Exception {
        mvc.perform(post("/api/drugs").contentType(MediaType.APPLICATION_JSON).content("{\"ka\":1}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void unknownDrugIs404() throws Exception {
        when(drugs.obter(99)).thenThrow(ApiException.notFound("não encontrado"));
        mvc.perform(get("/api/drugs/99")).andExpect(status().isNotFound());
    }
}
