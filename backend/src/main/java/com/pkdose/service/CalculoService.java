package com.pkdose.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pkdose.config.PkProperties;
import com.pkdose.domain.Calculo;
import com.pkdose.domain.Drug;
import com.pkdose.pk.PkClient;
import com.pkdose.repo.CalculoRepository;
import com.pkdose.web.ApiException;
import com.pkdose.web.Dtos.CalculoRequest;
import com.pkdose.web.Dtos.CalculoResumoDto;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalculoService {
    private static final Logger log = LoggerFactory.getLogger(CalculoService.class);

    private final DrugService drugs;
    private final CalculoRepository repo;
    private final PkClient pk;
    private final PkProperties props;
    private final ObjectMapper mapper;

    public CalculoService(DrugService drugs, CalculoRepository repo, PkClient pk,
                          PkProperties props, ObjectMapper mapper) {
        this.drugs = drugs;
        this.repo = repo;
        this.pk = pk;
        this.props = props;
        this.mapper = mapper;
    }

    // ------------------------------------------------------------------ validação
    public List<String> validar(CalculoRequest r) {
        List<String> e = new ArrayList<>();
        if (r.doseMg() != null && !(r.doseMg() > 0)) e.add("dose_mg: deve ser > 0");
        faixa(e, "peso_kg", r.pesoKg(), props.pesoMinKg(), props.pesoMaxKg(), "kg");
        faixa(e, "idade", r.idade(), props.idadeMinAnos(), props.idadeMaxAnos(), "anos");
        faixa(e, "creatinina_mg_dl", r.creatininaMgDl(), props.creatininaMinMgDl(), props.creatininaMaxMgDl(), "mg/dL");
        if (r.sexo() != null && !r.sexo().matches("(?i)[MF]")) e.add("sexo: use 'M' ou 'F'");
        if (r.modo() != null && !List.of("unica", "multipla").contains(r.modo())) {
            e.add("modo: use 'unica' ou 'multipla'");
        }
        if (r.tauH() != null && !(r.tauH() > 0)) e.add("tau_h: deve ser > 0 (ou nulo para recomendar)");
        if (r.nDoses() != null && r.nDoses() < 1) e.add("n_doses: deve ser >= 1 (ou nulo para estado estacionário)");
        if (r.nDoses() != null && r.nDoses() > 1000) e.add("n_doses: máximo 1000");
        return e;
    }

    private static void faixa(List<String> e, String campo, Double v, double min, double max, String un) {
        if (v == null) return;
        if (!Double.isFinite(v) || v < min || v > max) {
            e.add(campo + ": " + v + " fora da faixa plausível [" + fmt(min) + ", " + fmt(max) + "] " + un);
        }
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    // ------------------------------------------------------------------ cálculo
    @Transactional
    public ObjectNode calcular(CalculoRequest r) {
        long t0 = System.nanoTime();
        List<String> erros = validar(r);
        if (!erros.isEmpty()) {
            log.warn("cálculo rejeitado (422): {}", erros);
            throw ApiException.unprocessable("Dados do paciente/dose fora do permitido", erros);
        }
        Drug d = drugs.buscar(r.drugId());
        List<String> faltantes = DrugService.faltantes(d);
        if (!d.isCompleto() || !faltantes.isEmpty()) {
            log.warn("cálculo rejeitado (409): fármaco {} incompleto, faltam {}", d.getId(), faltantes);
            throw ApiException.conflict("Fármaco \"" + d.getNome() + "\" está incompleto e não pode ser calculado",
                    faltantes.stream().map(p -> "parâmetro ausente: " + p).toList(),
                    Map.of("parametros_faltantes", faltantes));
        }

        boolean mulher = r.sexo().equalsIgnoreCase("F");
        PatientModel.Result pac = PatientModel.adjust(r.idade(), r.pesoKg(), r.creatininaMgDl(), mulher,
                d.getVRef(), d.getPesoRef(), d.getClRef(), d.getFe(), d.getTfgRef());

        List<String> avisos = new ArrayList<>();
        double tauMax = props.tauMaxH();
        if (pac.tfg() < props.tfgBaixaLimiteMlMin()) {
            tauMax = Math.min(tauMax, props.tfgBaixaTauMaxH());
            avisos.add(String.format("TFG baixa (%.1f mL/min < %.0f): τ_max limitado a %.0f h. "
                            + "Reavalie a dose com o prescritor.", pac.tfg(), props.tfgBaixaLimiteMlMin(),
                    props.tfgBaixaTauMaxH()));
        }

        ObjectNode req = mapper.createObjectNode();
        req.put("V_L", pac.v());
        req.put("ke_1_h", pac.ke());
        req.put("ka_1_h", d.getKa());
        req.put("F", d.getF());
        req.put("dose_mg", r.doseMg());
        req.put("c_eficaz_mg_l", d.getCEficaz());
        req.put("c_toxica_mg_l", d.getCToxica());
        req.put("modo", r.modo());
        if (r.tauH() != null) req.put("tau_h", r.tauH());
        if (r.nDoses() != null) req.put("n_doses", r.nDoses());
        req.put("tau_min_h", props.tauMinH());
        req.put("tau_max_h", tauMax);

        log.info("calcular drug={} entrada={} paciente(tfg={}, V={}, CL={}, ke={}) pk_req={}",
                d.getId(), r, pac.tfg(), pac.v(), pac.cl(), pac.ke(), req);
        long t1 = System.nanoTime();
        JsonNode pkOut = pk.analisar(req);
        double msPk = (System.nanoTime() - t1) / 1e6;
        if (pkOut == null || !pkOut.isObject()) {
            throw new com.pkdose.pk.PkServiceException(org.springframework.http.HttpStatus.BAD_GATEWAY,
                    "pk-service devolveu resposta vazia", null);
        }

        ObjectNode out = mapper.createObjectNode();
        ObjectNode paciente = out.putObject("paciente");
        paciente.put("tfg", pac.tfg());
        paciente.put("V", pac.v());
        paciente.put("CL", pac.cl());
        paciente.put("ke", pac.ke());
        paciente.put("t_half", pac.tHalf());
        // demais blocos do pk-service, na ordem do contrato
        for (String k : List.of("dose_unica", "regime", "curva", "curva_ss", "sensibilidade", "justificativa")) {
            if (pkOut.has(k)) out.set(k, pkOut.get(k));
        }
        out.set("hipoteses", hipoteses(d, pac, mulher));
        ArrayNode av = out.putArray("avisos");
        avisos.forEach(av::add);
        if (pkOut.has("avisos")) pkOut.get("avisos").forEach(av::add);
        String versao = pkOut.path("versao_modelo").asText("desconhecida");
        out.put("versao_modelo", versao);

        Calculo c = new Calculo();
        c.setDrug(d);
        c.setEntrada(mapper.convertValue(r, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}));
        c.setSaida(mapper.convertValue(out, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}));
        c.setVersaoModelo(versao);
        Calculo salvo = repo.saveAndFlush(c);

        ObjectNode resposta = mapper.createObjectNode();
        resposta.put("id", salvo.getId());
        resposta.put("drug_id", d.getId());
        resposta.put("drug_nome", d.getNome());
        resposta.setAll(out);
        double ms = (System.nanoTime() - t0) / 1e6;
        log.info("calculo id={} drug={} viavel={} tau_rec={} tempo_total_ms={} tempo_pk_ms={}", salvo.getId(),
                d.getId(), out.path("regime").path("viavel"), out.path("regime").path("tau_recomendado"),
                String.format("%.1f", ms), String.format("%.1f", msPk));
        return resposta;
    }

    private ArrayNode hipoteses(Drug d, PatientModel.Result p, boolean mulher) {
        ArrayNode a = mapper.createArrayNode();
        a.add("Modelo de 1 compartimento, absorção oral de 1ª ordem, farmacocinética linear (Bateman).");
        a.add(String.format("V escala linearmente com o peso: V = V_ref·(peso/peso_ref) = %.4g·(peso/%.4g) L.",
                d.getVRef(), d.getPesoRef()));
        a.add(String.format("TFG por Cockcroft-Gault%s; TFG_ref = %.4g mL/min (população do estudo).",
                mulher ? " (×0,85, sexo feminino)" : "", d.getTfgRef()));
        a.add(String.format("CL = CL_nr + CL_r_ref·(TFG/TFG_ref), com fe = %.3g: CL_nr = %.4g L/h, CL_r_ref = %.4g L/h.",
                d.getFe(), (1 - d.getFe()) * d.getClRef(), d.getFe() * d.getClRef()));
        a.add("F e ka constantes entre pacientes" + ("estimado".equals(d.getKaMetodo())
                ? " (ka foi ESTIMADO a partir do Tmax observado, não publicado)." : "."));
        a.add("Limiares C_eficaz = " + d.getCEficaz() + " mg/L e C_tóxica = " + d.getCToxica() + " mg/L tratados como fixos.");
        return a;
    }

    // ------------------------------------------------------------------ histórico
    @Transactional(readOnly = true)
    public List<CalculoResumoDto> listar(Integer drugId, int page, int size) {
        PageRequest pr = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "criadoEm", "id"));
        var pagina = drugId == null ? repo.findAll(pr) : repo.findByDrugId(drugId, pr);
        return pagina.stream().map(c -> {
            Map<String, Object> regime = c.getSaida() != null && c.getSaida().get("regime") instanceof Map<?, ?> m
                    ? castMap(m) : Map.of();
            return new CalculoResumoDto(c.getId(), c.getCriadoEm(), c.getDrug().getId(), c.getDrug().getNome(),
                    c.getEntrada(), regime.get("viavel") instanceof Boolean b ? b : null,
                    regime.get("tau_recomendado") instanceof Number n ? n.doubleValue() : null,
                    c.getVersaoModelo());
        }).toList();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Map<?, ?> m) {
        return (Map<String, Object>) m;
    }

    @Transactional(readOnly = true)
    public ObjectNode obter(Integer id) {
        Calculo c = repo.findById(id).orElseThrow(() -> ApiException.notFound("Cálculo " + id + " não encontrado"));
        ObjectNode n = mapper.createObjectNode();
        n.put("id", c.getId());
        n.put("criado_em", c.getCriadoEm() == null ? null : c.getCriadoEm().toString());
        n.put("drug_id", c.getDrug().getId());
        n.put("drug_nome", c.getDrug().getNome());
        n.set("entrada", mapper.valueToTree(c.getEntrada()));
        n.setAll((ObjectNode) mapper.valueToTree(c.getSaida()));
        return n;
    }
}
