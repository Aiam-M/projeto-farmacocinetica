package com.pkdose.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integração com PostgreSQL REAL (Testcontainers; a migração Flyway V1 roda de verdade) e com o PkClient REAL,
 * apontado para um servidor HTTP local que imita o pk-service. Pula automaticamente se não houver Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class ApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    // --- pk-service falso (HTTP real) ---
    static final AtomicReference<String> ultimoCorpo = new AtomicReference<>();
    static final AtomicInteger chamadas = new AtomicInteger();
    static final HttpServer pkFake = iniciarPkFake();

    static HttpServer iniciarPkFake() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/pk/analisar", ex -> {
                ultimoCorpo.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                chamadas.incrementAndGet();
                byte[] resp = ("{\"dose_unica\":{\"tmax\":1.0,\"cmax\":0.1,\"auc\":1.0,\"segunda_derivada\":-0.1,\"t_half\":2.0},"
                        + "\"regime\":{\"viavel\":true,\"tau_recomendado\":12.0,\"cmax_ss\":0.3,\"cmin_ss\":0.05},"
                        + "\"curva\":[{\"t\":0.0,\"c\":0.0},{\"t\":1.0,\"c\":0.1}],\"curva_ss\":[],\"sensibilidade\":{},"
                        + "\"justificativa\":\"texto\",\"avisos\":[\"aviso-do-pk\"],\"versao_modelo\":\"fake-v1\"}")
                        .getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(200, resp.length);
                ex.getResponseBody().write(resp);
                ex.close();
            });
            s.start();
            return s;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("pk.service-url", () -> "http://127.0.0.1:" + pkFake.getAddress().getPort());
    }

    @AfterAll
    static void parar() {
        pkFake.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;

    @BeforeEach
    void zerar() {
        chamadas.set(0);
        ultimoCorpo.set(null);
    }

    // ------------------------------------------------------------------ helpers
    private static String nomeUnico(String base) {
        return base + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    private JsonNode json(MvcResult r) throws Exception {
        return mapper.readTree(r.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private int criarFarmaco(String nome, boolean completo) throws Exception {
        String corpo = completo
                ? "{\"nome\":\"" + nome + "\",\"f\":1,\"v_ref\":34,\"peso_ref\":70,\"cl_ref\":12,\"fe\":0.6,\"tfg_ref\":75,"
                + "\"ka\":1.5,\"ka_metodo\":\"publicado\",\"c_eficaz\":0.05,\"c_toxica\":0.6,"
                + "\"fontes\":[{\"parametro\":\"ka\",\"valor\":1.5,\"unidade\":\"1/h\",\"populacao\":\"adultos\","
                + "\"fonte_doi\":\"10.0000/teste\",\"metodo\":\"teste\"}]}"
                : "{\"nome\":\"" + nome + "\",\"ka\":1.5}";
        MvcResult r = mvc.perform(post("/api/drugs").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn();
        return json(r).get("id").asInt();
    }

    private static String calculoBody(int drugId, String extra) {
        return "{\"drug_id\":" + drugId + ",\"dose_mg\":25,\"peso_kg\":70,\"idade\":55,\"sexo\":\"M\","
                + "\"creatinina_mg_dl\":1.1,\"modo\":\"multipla\"" + extra + "}";
    }

    // ------------------------------------------------------------------ banco / migração
    @Test
    void flywayCriouAsTabelasDoDocumento() {
        Integer n = jdbc.queryForObject("select count(*) from information_schema.tables where table_name in "
                + "('drug','drug_param_source','calculo')", Integer.class);
        assertThat(n).isEqualTo(3);
        assertThat(jdbc.queryForObject("select data_type from information_schema.columns "
                + "where table_name='calculo' and column_name='entrada'", String.class)).isEqualTo("jsonb");
    }

    // ------------------------------------------------------------------ fármacos
    @Test
    void cadastroPersisteFontesECompletoEBuscaIgnoraAcento() throws Exception {
        String nome = nomeUnico("Ácido Teste");
        int id = criarFarmaco(nome, true);
        mvc.perform(get("/api/drugs/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.completo").value(true))
                .andExpect(jsonPath("$.parametros_faltantes").isEmpty())
                .andExpect(jsonPath("$.fontes[0].fonte_doi").value("10.0000/teste"))
                .andExpect(jsonPath("$.origem").value("manual"));
        // busca sem acento e em outra caixa
        MvcResult r = mvc.perform(get("/api/drugs").param("q", "ACIDO TESTE")).andExpect(status().isOk()).andReturn();
        assertThat(json(r).findValuesAsText("nome")).contains(nome);
        // filtro completo
        r = mvc.perform(get("/api/drugs").param("completo", "false")).andReturn();
        assertThat(json(r).findValuesAsText("nome")).doesNotContain(nome);
    }

    @Test
    void nomeDuplicadoComOutraGrafiaVira409ENaoPoluiOBanco() throws Exception {
        String nome = nomeUnico("Paracetamol");
        criarFarmaco(nome, false);
        String variante = "  " + nome.toUpperCase().replace("PARACETAMOL", "PARACETAMÓL") + " ";
        mvc.perform(post("/api/drugs").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"" + variante + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.extra.drug_id_existente").isNumber());
        Integer qtd = jdbc.queryForObject("select count(*) from drug where nome_normalizado = ?", Integer.class,
                com.pkdose.service.NameNormalizer.normalizar(nome));
        assertThat(qtd).isEqualTo(1);
    }

    @Test
    void restricaoUniqueDoBancoBarraDuplicataMesmoSemPassarPelaAplicacao() {
        String nome = nomeUnico("Unique");
        String norm = com.pkdose.service.NameNormalizer.normalizar(nome);
        jdbc.update("insert into drug(nome, nome_normalizado) values (?, ?)", nome, norm);
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DuplicateKeyException.class,
                () -> jdbc.update("insert into drug(nome, nome_normalizado) values (?, ?)", nome + "x", norm));
    }

    @Test
    void validacaoDeFaixasDoFarmacoRetorna422() throws Exception {
        mvc.perform(post("/api/drugs").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"" + nomeUnico("Ruim") + "\",\"f\":1.7,\"ka\":-1,\"via\":\"iv\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detalhes.length()").value(3));
    }

    @Test
    void putCompletaFarmacoEMarcaCompleto() throws Exception {
        String nome = nomeUnico("Incompleto");
        int id = criarFarmaco(nome, false);
        mvc.perform(get("/api/drugs/" + id)).andExpect(jsonPath("$.completo").value(false));
        mvc.perform(put("/api/drugs/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"" + nome + "\",\"f\":1,\"v_ref\":30,\"cl_ref\":10,\"fe\":0.5,"
                                + "\"tfg_ref\":80,\"c_eficaz\":0.1,\"c_toxica\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completo").value(true))
                .andExpect(jsonPath("$.ka").value(1.5)); // mantido (campo nulo no PUT não apaga)
    }

    // ------------------------------------------------------------------ cálculo
    @Test
    void calculoEmFarmacoIncompletoRetorna409ComFaltantesESemChamarOPk() throws Exception {
        int id = criarFarmaco(nomeUnico("Faltando"), false);
        mvc.perform(post("/api/calculos").contentType(MediaType.APPLICATION_JSON).content(calculoBody(id, "")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.extra.parametros_faltantes").isArray());
        assertThat(chamadas.get()).isZero();
    }

    @Test
    void calculoChamaOPkPorHttpRealSalvaJsonbELeDeVolta() throws Exception {
        int id = criarFarmaco(nomeUnico("Calculavel"), true);
        MvcResult r = mvc.perform(post("/api/calculos").contentType(MediaType.APPLICATION_JSON)
                        .content(calculoBody(id, "")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.regime.tau_recomendado").value(12.0))
                .andExpect(jsonPath("$.versao_modelo").value("fake-v1"))
                .andExpect(jsonPath("$.paciente.tfg").isNumber())
                .andExpect(jsonPath("$.hipoteses").isNotEmpty())
                .andReturn();
        int calcId = json(r).get("id").asInt();

        // o corpo realmente chegou ao pk-service (regressão do bug de "corpo vazio")
        assertThat(chamadas.get()).isEqualTo(1);
        JsonNode enviado = mapper.readTree(ultimoCorpo.get());
        assertThat(enviado.get("V_L").asDouble()).isEqualTo(34.0);                 // 34 * 70/70
        assertThat(enviado.get("ka_1_h").asDouble()).isEqualTo(1.5);
        assertThat(enviado.get("c_toxica_mg_l").asDouble()).isEqualTo(0.6);
        assertThat(enviado.get("modo").asText()).isEqualTo("multipla");
        assertThat(enviado.get("tau_max_h").asDouble()).isEqualTo(48.0);
        assertThat(enviado.has("tau_h")).isFalse();

        // persistido como JSONB e consultável no SQL
        assertThat(jdbc.queryForObject("select saida->'regime'->>'tau_recomendado' from calculo where id = ?",
                String.class, calcId)).isEqualTo("12.0");
        assertThat(jdbc.queryForObject("select entrada->>'modo' from calculo where id = ?", String.class, calcId))
                .isEqualTo("multipla");
        assertThat(jdbc.queryForObject("select versao_modelo from calculo where id = ?", String.class, calcId))
                .isEqualTo("fake-v1");

        // leitura de volta pela API
        mvc.perform(get("/api/calculos/" + calcId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.entrada.dose_mg").value(25.0))
                .andExpect(jsonPath("$.regime.tau_recomendado").value(12.0))
                .andExpect(jsonPath("$.curva.length()").value(2))
                .andExpect(jsonPath("$.criado_em").isNotEmpty());
        // histórico filtrado por fármaco
        mvc.perform(get("/api/calculos").param("drug_id", String.valueOf(id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(calcId))
                .andExpect(jsonPath("$[0].viavel").value(true))
                .andExpect(jsonPath("$[0].tau_recomendado").value(12.0));
    }

    @Test
    void tfgBaixaLimitaTauMaxNoPedidoEnviadoAoPk() throws Exception {
        int id = criarFarmaco(nomeUnico("RenalBaixa"), true);
        mvc.perform(post("/api/calculos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"drug_id\":" + id + ",\"dose_mg\":25,\"peso_kg\":50,\"idade\":90,\"sexo\":\"F\","
                                + "\"creatinina_mg_dl\":3,\"modo\":\"multipla\",\"tau_h\":12,\"n_doses\":4}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.avisos[0]").value(org.hamcrest.Matchers.containsString("TFG baixa")));
        JsonNode enviado = mapper.readTree(ultimoCorpo.get());
        assertThat(enviado.get("tau_max_h").asDouble()).isEqualTo(24.0);
        assertThat(enviado.get("tau_h").asDouble()).isEqualTo(12.0);
        assertThat(enviado.get("n_doses").asInt()).isEqualTo(4);
    }

    @Test
    void entradaForaDeFaixaRetorna422SemTocarNoBancoNemNoPk() throws Exception {
        int id = criarFarmaco(nomeUnico("Faixa"), true);
        Integer antes = jdbc.queryForObject("select count(*) from calculo", Integer.class);
        mvc.perform(post("/api/calculos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"drug_id\":" + id + ",\"dose_mg\":25,\"peso_kg\":500,\"idade\":55,\"sexo\":\"M\","
                                + "\"creatinina_mg_dl\":1.1,\"modo\":\"multipla\"}"))
                .andExpect(status().isUnprocessableEntity());
        assertThat(jdbc.queryForObject("select count(*) from calculo", Integer.class)).isEqualTo(antes);
        assertThat(chamadas.get()).isZero();
    }

    @Test
    void farmacoComHistoricoNaoPodeSerRemovidoMasSemHistoricoPode() throws Exception {
        int comHistorico = criarFarmaco(nomeUnico("ComHistorico"), true);
        mvc.perform(post("/api/calculos").contentType(MediaType.APPLICATION_JSON)
                .content(calculoBody(comHistorico, ""))).andExpect(status().isCreated());
        mvc.perform(delete("/api/drugs/" + comHistorico)).andExpect(status().isConflict());
        mvc.perform(get("/api/drugs/" + comHistorico)).andExpect(status().isOk());

        int semHistorico = criarFarmaco(nomeUnico("SemHistorico"), true);
        mvc.perform(delete("/api/drugs/" + semHistorico)).andExpect(status().isNoContent());
        mvc.perform(get("/api/drugs/" + semHistorico)).andExpect(status().isNotFound());
        // fontes removidas em cascata
        assertThat(jdbc.queryForObject("select count(*) from drug_param_source where drug_id = ?", Integer.class,
                semHistorico)).isZero();
    }

    // ------------------------------------------------------------------ import / export
    @Test
    void importCsvEJsonEExportRoundTrip() throws Exception {
        String a = nomeUnico("CsvA"), b = nomeUnico("CsvB");
        String csv = "nome,f,v_ref,peso_ref,cl_ref,fe,tfg_ref,ka,ka_metodo,c_eficaz,c_toxica,fonte_doi,populacao\n"
                + a + ",1,30,70,10,0.5,80,1.2,publicado,0.1,1,10.1/csv,adultos\n"
                + b + ",0.8,,,,,,2,estimado,,,,\n";
        mvc.perform(post("/api/drugs/import").contentType("text/csv").content(csv))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.criados").value(2))
                .andExpect(jsonPath("$.itens[0].resultado").value("criado"))
                .andExpect(jsonPath("$.itens[1].detalhes[0]").value(org.hamcrest.Matchers.containsString("incompleto")));
        // reimportar: duplicados
        mvc.perform(post("/api/drugs/import").contentType("text/csv").content(csv))
                .andExpect(jsonPath("$.criados").value(0)).andExpect(jsonPath("$.duplicados").value(2));

        String c = nomeUnico("Json");
        mvc.perform(post("/api/drugs/import").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"nome\":\"" + c + "\",\"ka\":1.1}]"))
                .andExpect(jsonPath("$.criados").value(1));

        // fontes do CSV foram gravadas por parâmetro
        Integer fontes = jdbc.queryForObject("select count(*) from drug_param_source s join drug d on d.id=s.drug_id "
                + "where d.nome = ? and s.fonte_doi = '10.1/csv'", Integer.class, a);
        assertThat(fontes).isEqualTo(9);

        MvcResult exp = mvc.perform(get("/api/drugs/export").param("formato", "csv")).andExpect(status().isOk()).andReturn();
        assertThat(exp.getResponse().getContentAsString(StandardCharsets.UTF_8)).contains(a).contains(b).contains(c);
        MvcResult expJson = mvc.perform(get("/api/drugs/export")).andExpect(status().isOk()).andReturn();
        assertThat(json(expJson).findValuesAsText("nome")).contains(a, b, c);
    }
}
