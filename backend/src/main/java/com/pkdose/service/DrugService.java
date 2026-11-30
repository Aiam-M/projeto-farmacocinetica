package com.pkdose.service;

import com.pkdose.domain.Drug;
import com.pkdose.domain.DrugParamSource;
import com.pkdose.repo.DrugRepository;
import com.pkdose.web.ApiException;
import com.pkdose.web.Dtos.*;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DrugService {
    private static final Logger log = LoggerFactory.getLogger(DrugService.class);
    private static final List<String> ORIGENS = List.of("manual", "pkdb", "csv");
    private static final List<String> KA_METODOS = List.of("publicado", "estimado");

    private final DrugRepository repo;

    public DrugService(DrugRepository repo) {
        this.repo = repo;
    }

    // ------------------------------------------------------------------ consulta
    @Transactional(readOnly = true)
    public List<DrugResumoDto> listar(String q, Boolean completo) {
        Specification<Drug> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                ps.add(cb.like(root.get("nomeNormalizado"), "%" + escapeLike(NameNormalizer.normalizar(q)) + "%", '\\'));
            }
            if (completo != null) ps.add(cb.equal(root.get("completo"), completo));
            return cb.and(ps.toArray(Predicate[]::new));
        };
        return repo.findAll(spec, Sort.by("nome").ascending()).stream()
                .map(d -> new DrugResumoDto(d.getId(), d.getNome(), d.getVia(), d.isCompleto(),
                        d.getOrigem(), faltantes(d)))
                .toList();
    }

    @Transactional(readOnly = true)
    public DrugDto obter(Integer id) {
        return toDto(buscar(id));
    }

    @Transactional(readOnly = true)
    public Drug buscar(Integer id) {
        return repo.findById(id).orElseThrow(() -> ApiException.notFound("Fármaco " + id + " não encontrado"));
    }

    // ------------------------------------------------------------------ criação / edição
    @Transactional
    public DrugDto criar(DrugInput in, String origemPadrao) {
        List<String> erros = validar(in);
        if (!erros.isEmpty()) throw ApiException.unprocessable("Dados do fármaco inválidos", erros);

        String nome = NameNormalizer.limpar(in.nome());
        String norm = NameNormalizer.normalizar(nome);
        repo.findByNomeNormalizado(norm).ifPresent(ex -> {
            throw ApiException.conflict("Já existe um fármaco com este nome: \"" + ex.getNome() + "\"",
                    List.of("Use o fármaco existente (id=" + ex.getId() + ") ou atualize-o com PUT /api/drugs/" + ex.getId()),
                    Map.of("drug_id_existente", ex.getId()));
        });

        Drug d = new Drug();
        d.setNome(nome);
        d.setNomeNormalizado(norm);
        aplicar(d, in, origemPadrao);
        try {
            Drug salvo = repo.saveAndFlush(d);
            log.info("fármaco criado id={} nome={} origem={} completo={}", salvo.getId(), salvo.getNome(),
                    salvo.getOrigem(), salvo.isCompleto());
            return toDto(salvo);
        } catch (DataIntegrityViolationException e) { // corrida entre requisições
            throw ApiException.conflict("Já existe um fármaco com este nome", List.of(), null);
        }
    }

    /** Atualização completa dos campos informados (campos null mantêm o valor atual). */
    @Transactional
    public DrugDto atualizar(Integer id, DrugInput in) {
        Drug d = buscar(id);
        List<String> erros = validar(in);
        if (!erros.isEmpty()) throw ApiException.unprocessable("Dados do fármaco inválidos", erros);

        String norm = NameNormalizer.normalizar(in.nome());
        repo.findByNomeNormalizado(norm).filter(o -> !o.getId().equals(id)).ifPresent(ex -> {
            throw ApiException.conflict("Já existe outro fármaco com este nome: \"" + ex.getNome() + "\"",
                    List.of(), Map.of("drug_id_existente", ex.getId()));
        });
        d.setNome(NameNormalizer.limpar(in.nome()));
        d.setNomeNormalizado(norm);
        aplicarParciais(d, in);
        if (in.fontes() != null) {
            d.getFontes().clear();
            in.fontes().forEach(f -> d.addFonte(toFonte(f)));
        }
        d.setCompleto(faltantes(d).isEmpty());
        log.info("fármaco atualizado id={} completo={}", id, d.isCompleto());
        return toDto(repo.saveAndFlush(d));
    }

    @Transactional
    public void remover(Integer id) {
        Drug d = buscar(id);
        try {
            repo.delete(d);
            repo.flush();
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("Fármaco possui cálculos no histórico e não pode ser removido", List.of(), null);
        }
    }

    // ------------------------------------------------------------------ exportação
    @Transactional(readOnly = true)
    public List<DrugDto> exportar() {
        return repo.findAll(Sort.by("nome")).stream().map(this::toDto).toList();
    }

    // ------------------------------------------------------------------ regras
    /** Parâmetros obrigatórios para o cálculo que ainda não estão preenchidos. */
    public static List<String> faltantes(Drug d) {
        List<String> m = new ArrayList<>();
        if (d.getF() == null) m.add("f");
        if (d.getVRef() == null) m.add("v_ref");
        if (d.getPesoRef() == null) m.add("peso_ref");
        if (d.getClRef() == null) m.add("cl_ref");
        if (d.getFe() == null) m.add("fe");
        if (d.getTfgRef() == null) m.add("tfg_ref");
        if (d.getKa() == null) m.add("ka");
        if (d.getCEficaz() == null) m.add("c_eficaz");
        if (d.getCToxica() == null) m.add("c_toxica");
        return m;
    }

    /** Valida valores informados (faixas físicas). Nulo é permitido: fármaco fica incompleto. */
    public static List<String> validar(DrugInput in) {
        List<String> e = new ArrayList<>();
        if (in.nome() == null || in.nome().isBlank()) e.add("nome: obrigatório");
        if (in.via() != null && !in.via().isBlank() && !"oral".equalsIgnoreCase(in.via().strip())) {
            e.add("via: o modelo suporta apenas absorção oral (recebido \"" + in.via() + "\")");
        }
        if (in.f() != null && !(in.f() > 0 && in.f() <= 1)) e.add("f: deve estar em (0, 1]");
        pos(e, "v_ref (L)", in.vRef());
        pos(e, "peso_ref (kg)", in.pesoRef());
        pos(e, "cl_ref (L/h)", in.clRef());
        if (in.fe() != null && !(in.fe() >= 0 && in.fe() <= 1)) e.add("fe: deve estar em [0, 1]");
        pos(e, "tfg_ref (mL/min)", in.tfgRef());
        pos(e, "ka (1/h)", in.ka());
        pos(e, "c_eficaz (mg/L)", in.cEficaz());
        pos(e, "c_toxica (mg/L)", in.cToxica());
        if (in.cEficaz() != null && in.cToxica() != null && in.cEficaz() >= in.cToxica()) {
            e.add("c_eficaz deve ser menor que c_toxica");
        }
        if (in.kaMetodo() != null && !in.kaMetodo().isBlank() && !KA_METODOS.contains(in.kaMetodo())) {
            e.add("ka_metodo: use 'publicado' ou 'estimado'");
        }
        if (in.origem() != null && !in.origem().isBlank() && !ORIGENS.contains(in.origem())) {
            e.add("origem: use 'manual', 'pkdb' ou 'csv'");
        }
        return e;
    }

    private static void pos(List<String> e, String nome, Double v) {
        if (v != null && !(v > 0 && Double.isFinite(v))) e.add(nome + ": deve ser > 0");
    }

    private void aplicar(Drug d, DrugInput in, String origemPadrao) {
        d.setVia("oral");
        d.setOrigem(in.origem() != null && !in.origem().isBlank() ? in.origem() : origemPadrao);
        d.setPesoRef(70.0); // padrão do esquema; sobrescrito abaixo se informado
        aplicarParciais(d, in);
        if (in.fontes() != null) in.fontes().forEach(f -> d.addFonte(toFonte(f)));
        d.setCompleto(faltantes(d).isEmpty());
    }

    private void aplicarParciais(Drug d, DrugInput in) {
        if (in.f() != null) d.setF(in.f());
        if (in.vRef() != null) d.setVRef(in.vRef());
        if (in.pesoRef() != null) d.setPesoRef(in.pesoRef());
        if (in.clRef() != null) d.setClRef(in.clRef());
        if (in.fe() != null) d.setFe(in.fe());
        if (in.tfgRef() != null) d.setTfgRef(in.tfgRef());
        if (in.ka() != null) d.setKa(in.ka());
        if (in.kaMetodo() != null && !in.kaMetodo().isBlank()) d.setKaMetodo(in.kaMetodo());
        if (in.cEficaz() != null) d.setCEficaz(in.cEficaz());
        if (in.cToxica() != null) d.setCToxica(in.cToxica());
        if (in.origem() != null && !in.origem().isBlank()) d.setOrigem(in.origem());
    }

    private static DrugParamSource toFonte(FonteDto f) {
        DrugParamSource s = new DrugParamSource();
        s.setParametro(f.parametro() == null ? "?" : f.parametro());
        s.setValor(f.valor());
        s.setUnidade(f.unidade());
        s.setPopulacao(f.populacao());
        s.setFonteDoi(f.fonteDoi());
        s.setMetodo(f.metodo());
        return s;
    }

    public DrugDto toDto(Drug d) {
        List<FonteDto> fontes = d.getFontes().stream()
                .map(s -> new FonteDto(s.getParametro(), s.getValor(), s.getUnidade(), s.getPopulacao(),
                        s.getFonteDoi(), s.getMetodo()))
                .toList();
        return new DrugDto(d.getId(), d.getNome(), d.getVia(), d.getF(), d.getVRef(), d.getPesoRef(),
                d.getClRef(), d.getFe(), d.getTfgRef(), d.getKa(), d.getKaMetodo(), d.getCEficaz(),
                d.getCToxica(), d.isCompleto(), d.getOrigem(), faltantes(d), fontes);
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
