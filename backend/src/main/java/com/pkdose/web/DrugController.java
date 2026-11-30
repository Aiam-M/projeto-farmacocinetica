package com.pkdose.web;

import com.pkdose.service.DrugImportService;
import com.pkdose.service.DrugService;
import com.pkdose.web.Dtos.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/drugs")
public class DrugController {
    private final DrugService drugs;
    private final DrugImportService importer;

    public DrugController(DrugService drugs, DrugImportService importer) {
        this.drugs = drugs;
        this.importer = importer;
    }

    /** GET /api/drugs?q=&completo= */
    @GetMapping
    public List<DrugResumoDto> listar(@RequestParam(required = false) String q,
                                      @RequestParam(required = false) Boolean completo) {
        return drugs.listar(q, completo);
    }

    @GetMapping("/{id}")
    public DrugDto obter(@PathVariable Integer id) {
        return drugs.obter(id);
    }

    /** Cadastro manual: nome obrigatório; nome repetido (ignorando acento/caixa) -> 409. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DrugDto criar(@Valid @RequestBody DrugInput in) {
        return drugs.criar(in, "manual");
    }

    @PutMapping("/{id}")
    public DrugDto atualizar(@PathVariable Integer id, @Valid @RequestBody DrugInput in) {
        return drugs.atualizar(id, in);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@PathVariable Integer id) {
        drugs.remover(id);
    }

    /** POST /api/drugs/import — corpo bruto, Content-Type text/csv ou application/json. */
    @PostMapping(value = "/import", consumes = {"text/csv", "application/json", "text/plain"})
    public ImportResultDto importar(@RequestBody String corpo,
                                    @RequestHeader(HttpHeaders.CONTENT_TYPE) String contentType) {
        return importer.importar(corpo, !contentType.toLowerCase().startsWith("application/json"));
    }

    /** GET /api/drugs/export?formato=csv|json */
    @GetMapping("/export")
    public ResponseEntity<?> exportar(@RequestParam(defaultValue = "json") String formato) {
        if ("csv".equalsIgnoreCase(formato)) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"farmacos.csv\"")
                    .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                    .body(importer.exportarCsv());
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"farmacos.json\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(drugs.exportar());
    }
}
