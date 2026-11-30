package com.pkdose.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pkdose.web.ApiException;
import com.pkdose.web.Dtos.*;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Importação/exportação de fármacos em CSV ou JSON. Nome duplicado é ignorado (não sobrescreve). */
@Service
public class DrugImportService {
    private static final Logger log = LoggerFactory.getLogger(DrugImportService.class);

    static final List<String> CSV_COLUNAS = List.of("nome", "via", "f", "v_ref", "peso_ref", "cl_ref", "fe",
            "tfg_ref", "ka", "ka_metodo", "c_eficaz", "c_toxica", "origem", "fonte_doi", "populacao");
    private static final List<String> PARAMS_FONTE = List.of("f", "v_ref", "peso_ref", "cl_ref", "fe",
            "tfg_ref", "ka", "c_eficaz", "c_toxica");

    private final DrugService drugs;
    private final ObjectMapper mapper;

    public DrugImportService(DrugService drugs, ObjectMapper mapper) {
        this.drugs = drugs;
        this.mapper = mapper;
    }

    public ImportResultDto importar(String conteudo, boolean csv) {
        List<DrugInput> itens = csv ? lerCsv(conteudo) : lerJson(conteudo);
        List<ImportItem> res = new ArrayList<>();
        int criados = 0, dup = 0, inv = 0;
        for (DrugInput in : itens) {
            try {
                DrugDto d = drugs.criar(in, csv ? "csv" : "manual");
                res.add(new ImportItem(in.nome(), "criado", d.id(), d.completo() ? List.of()
                        : List.of("incompleto: faltam " + d.parametrosFaltantes())));
                criados++;
            } catch (ApiException e) {
                boolean duplicado = e.getStatus().value() == 409;
                res.add(new ImportItem(in.nome(), duplicado ? "duplicado" : "invalido",
                        null, e.getDetalhes().isEmpty() ? List.of(e.getMessage()) : e.getDetalhes()));
                if (duplicado) dup++; else inv++;
            }
        }
        log.info("importação: recebidos={} criados={} duplicados={} inválidos={}", itens.size(), criados, dup, inv);
        return new ImportResultDto(itens.size(), criados, dup, inv, res);
    }

    // ------------------------------------------------------------------ leitura
    private List<DrugInput> lerJson(String s) {
        try {
            var tree = mapper.readTree(s);
            if (tree.isObject()) tree = mapper.createArrayNode().add(tree);
            return mapper.readValue(mapper.treeAsTokens(tree), new TypeReference<List<DrugInput>>() {});
        } catch (IOException e) {
            throw ApiException.unprocessable("JSON de importação inválido", List.of(String.valueOf(e.getMessage())));
        }
    }

    private List<DrugInput> lerCsv(String s) {
        try (CSVParser p = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true).setTrim(true).build().parse(new StringReader(s.replace("﻿", "")))) {
            if (!p.getHeaderMap().containsKey("nome")) {
                throw ApiException.unprocessable("CSV sem coluna 'nome'",
                        List.of("Colunas esperadas: " + String.join(",", CSV_COLUNAS)));
            }
            List<DrugInput> out = new ArrayList<>();
            for (CSVRecord r : p) {
                String doi = txt(r, "fonte_doi"), pop = txt(r, "populacao");
                List<FonteDto> fontes = new ArrayList<>();
                if (doi != null || pop != null) {
                    for (String par : PARAMS_FONTE) {
                        Double v = num(r, par);
                        if (v != null) fontes.add(new FonteDto(par, v, null, pop, doi,
                                par.equals("ka") ? txt(r, "ka_metodo") : null));
                    }
                }
                out.add(new DrugInput(txt(r, "nome"), txt(r, "via"), num(r, "f"), num(r, "v_ref"),
                        num(r, "peso_ref"), num(r, "cl_ref"), num(r, "fe"), num(r, "tfg_ref"), num(r, "ka"),
                        txt(r, "ka_metodo"), num(r, "c_eficaz"), num(r, "c_toxica"), txt(r, "origem"), fontes));
            }
            return out;
        } catch (IOException e) {
            throw ApiException.unprocessable("CSV de importação inválido", List.of(String.valueOf(e.getMessage())));
        }
    }

    private static String txt(CSVRecord r, String col) {
        if (!r.isMapped(col) || !r.isSet(col)) return null;
        String v = r.get(col);
        return v == null || v.isBlank() ? null : v.strip();
    }

    private static Double num(CSVRecord r, String col) {
        String v = txt(r, col);
        if (v == null) return null;
        try {
            return Double.valueOf(v.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw ApiException.unprocessable("Número inválido no CSV (linha " + r.getRecordNumber() + ")",
                    List.of(col + ": \"" + v + "\""));
        }
    }

    // ------------------------------------------------------------------ exportação
    public String exportarCsv() {
        StringWriter w = new StringWriter();
        try (CSVPrinter p = new CSVPrinter(w, CSVFormat.DEFAULT.builder().setHeader(CSV_COLUNAS.toArray(String[]::new)).build())) {
            for (DrugDto d : drugs.exportar()) {
                String doi = d.fontes().stream().map(FonteDto::fonteDoi).filter(x -> x != null && !x.isBlank())
                        .distinct().reduce((a, b) -> a + " | " + b).orElse(null);
                String pop = d.fontes().stream().map(FonteDto::populacao).filter(x -> x != null && !x.isBlank())
                        .findFirst().orElse(null);
                p.printRecord(d.nome(), d.via(), d.f(), d.vRef(), d.pesoRef(), d.clRef(), d.fe(), d.tfgRef(),
                        d.ka(), d.kaMetodo(), d.cEficaz(), d.cToxica(), d.origem(), doi, pop);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return w.toString();
    }
}
