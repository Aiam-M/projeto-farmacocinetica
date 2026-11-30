package com.pkdose.web;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pkdose.service.CalculoService;
import com.pkdose.web.Dtos.CalculoRequest;
import com.pkdose.web.Dtos.CalculoResumoDto;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/calculos")
public class CalculoController {
    private final CalculoService service;

    public CalculoController(CalculoService service) {
        this.service = service;
    }

    /** Calcula, salva e devolve o resultado. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ObjectNode calcular(@Valid @RequestBody CalculoRequest req) {
        return service.calcular(req);
    }

    @GetMapping
    public List<CalculoResumoDto> listar(@RequestParam(name = "drug_id", required = false) Integer drugId,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "50") int size) {
        return service.listar(drugId, page, size);
    }

    @GetMapping("/{id}")
    public ObjectNode obter(@PathVariable Integer id) {
        return service.obter(id);
    }
}
