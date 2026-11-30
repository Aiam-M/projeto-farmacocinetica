package com.pkdose.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.List;

/** DTOs da API. JSON em snake_case (configurado em application.yml). */
public final class Dtos {
    private Dtos() {}

    /** Fonte científica de um parâmetro. */
    public record FonteDto(String parametro, Double valor, String unidade, String populacao,
                           String fonteDoi, String metodo) {}

    /** Entrada para criar/atualizar/importar fármaco. Só 'nome' é obrigatório. */
    public record DrugInput(
            @NotBlank(message = "o nome do fármaco é obrigatório") String nome,
            String via, Double f, Double vRef, Double pesoRef, Double clRef, Double fe,
            Double tfgRef, Double ka, String kaMetodo, Double cEficaz, Double cToxica,
            String origem, @Valid List<FonteDto> fontes) {}

    public record DrugDto(
            Integer id, String nome, String via, Double f, Double vRef, Double pesoRef,
            Double clRef, Double fe, Double tfgRef, Double ka, String kaMetodo,
            Double cEficaz, Double cToxica, boolean completo, String origem,
            List<String> parametrosFaltantes, List<FonteDto> fontes) {}

    /** Item de listagem (sem fontes). */
    public record DrugResumoDto(Integer id, String nome, String via, boolean completo,
                                String origem, List<String> parametrosFaltantes) {}

    public record CalculoRequest(
            @NotNull(message = "drug_id é obrigatório") Integer drugId,
            @NotNull(message = "dose_mg é obrigatória") Double doseMg,
            @NotNull(message = "peso_kg é obrigatório") Double pesoKg,
            @NotNull(message = "idade é obrigatória") Double idade,
            @NotBlank(message = "sexo é obrigatório (M ou F)") String sexo,
            @NotNull(message = "creatinina_mg_dl é obrigatória") Double creatininaMgDl,
            @NotBlank(message = "modo é obrigatório ('unica' ou 'multipla')") String modo,
            Integer nDoses,
            Double tauH) {}

    public record CalculoResumoDto(Integer id, OffsetDateTime criadoEm, Integer drugId,
                                   String drugNome, Object entrada, Boolean viavel,
                                   Double tauRecomendado, String versaoModelo) {}

    public record ImportResultDto(int recebidos, int criados, int duplicados,
                                  int invalidos, List<ImportItem> itens) {}

    public record ImportItem(String nome, String resultado, Integer id, List<String> detalhes) {}
}
