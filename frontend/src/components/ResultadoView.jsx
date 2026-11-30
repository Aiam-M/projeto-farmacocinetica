import React, { useState } from "react";
import PkChart from "./PkChart.jsx";
import { Card, Metrica, Aviso } from "./ui.jsx";
import { fmt, fmtData } from "../format.js";

const TAU_EIXO_MAX = 48;

/** Régua 0–48 h com a janela viável [τ_b, τ_a] e o τ escolhido. */
function JanelaTau({ tauB, tauA, tau }) {
  if (tauB == null || tauA == null) return null;
  const W = 760;
  const m = 24;
  const x = (v) => m + (Math.min(Math.max(v, 0), TAU_EIXO_MAX) / TAU_EIXO_MAX) * (W - 2 * m);
  const viavel = tauB <= tauA;
  const marcas = [0, 6, 12, 18, 24, 30, 36, 42, 48];
  return (
    <svg viewBox={`0 0 ${W} 86`} className="janela" role="img" aria-label="Janela viável de τ">
      <line x1={m} x2={W - m} y1="40" y2="40" className="eixo" />
      {marcas.map((v) => (
        <g key={v}>
          <line x1={x(v)} x2={x(v)} y1="36" y2="44" className="eixo" />
          <text x={x(v)} y="62" textAnchor="middle" className="eixo-txt">{v}</text>
        </g>
      ))}
      <text x={W - m} y="80" textAnchor="end" className="eixo-rot">τ (h)</text>
      {viavel && (
        <rect x={x(tauB)} y="30" width={Math.max(x(tauA) - x(tauB), 2)} height="20" rx="4" className="janela-faixa" />
      )}
      {tau != null && (
        <g>
          <line x1={x(tau)} x2={x(tau)} y1="14" y2="56" className="janela-tau" />
          <text x={x(tau)} y="10" textAnchor="middle" className="janela-tau-txt">τ = {fmt(tau, 4)} h</text>
        </g>
      )}
    </svg>
  );
}

/** Procura trechos da curva acima do limiar tóxico (e, em dose única, se nunca chega ao eficaz). */
function analisarCurva(pontos, limite) {
  if (!Array.isArray(pontos) || pontos.length < 2 || limite == null) return null;
  let pico = pontos[0];
  let primeiro = null;
  let acima = 0;
  for (let i = 0; i < pontos.length; i++) {
    const p = pontos[i];
    if (p.c > pico.c) pico = p;
    if (p.c > limite && primeiro === null) primeiro = p.t;
    if (i > 0) {
      const q = pontos[i - 1];
      if ((p.c + q.c) / 2 > limite) acima += p.t - q.t;
    }
  }
  return { pico, primeiro, acima, excede: pico.c > limite * (1 + 1e-9) };
}

function AlertaToxicidade({ r, farmaco, entrada }) {
  const ctox = farmaco?.c_toxica != null ? Number(farmaco.c_toxica) : null;
  const cef = farmaco?.c_eficaz != null ? Number(farmaco.c_eficaz) : null;
  if (ctox == null) return null;
  const unica = entrada?.modo === "unica";
  // junta a curva exibida e, se houver, o intervalo em estado estacionário
  const a = analisarCurva(r.curva, ctox);
  const ass = analisarCurva(r.curva_ss, ctox);
  const maior = [a, ass].filter(Boolean).sort((x, y) => y.pico.c - x.pico.c)[0];
  const itens = [];
  if (maior && maior.excede) {
    itens.push(
      <Aviso key="tox" tipo="erro">
        <strong>⚠ Dose tóxica: a concentração ultrapassa o limite tóxico.</strong>
        <br />
        {unica ? "Com esta dose única" : "Neste esquema"}, o pico chega a <strong>{fmt(maior.pico.c)} mg/L</strong> (em t = {fmt(maior.pico.t, 3)} h),
        acima do limite tóxico de {fmt(ctox)} mg/L ({fmt(maior.pico.c / ctox, 3)}× o limite).
        {maior.acima > 0 && <> A concentração fica acima do limite por cerca de {fmt(maior.acima, 3)} h no trecho mostrado.</>}
        {" "}Reduza a dose ou, em múltiplas doses, aumente o intervalo τ.
      </Aviso>
    );
  }
  if (unica && cef != null && a && a.pico.c < cef) {
    itens.push(
      <Aviso key="ef" tipo="aviso">
        Com esta dose única, o pico ({fmt(a.pico.c)} mg/L) <strong>não alcança o nível eficaz</strong> ({fmt(cef)} mg/L).
      </Aviso>
    );
  }
  return itens.length ? <>{itens}</> : null;
}

function Banner({ r, entrada }) {
  const g = r.regime;
  if (!g) {
    return (
      <div className="banner banner-neutro">
        <span className="banner-rot">Dose única</span>
        <span className="banner-val">Sem intervalo τ a otimizar</span>
        <span className="banner-sub">
          Pico de {fmt(r.dose_unica?.cmax)} mg/L em {fmt(r.dose_unica?.tmax)} h após a dose.
        </span>
      </div>
    );
  }
  if (g.tau_recomendado == null && g.cmax_ss == null) {
    return (
      <div className="banner banner-ruim">
        <span className="banner-rot">Sem τ viável</span>
        <span className="banner-val">Nenhum intervalo atende eficácia e segurança</span>
        <ul className="banner-lista">
          {(g.motivos || []).map((m, i) => <li key={i}>{m}</li>)}
        </ul>
      </div>
    );
  }
  if (g.tau_recomendado != null) {
    const pratico = g.tau_pratico;
    return (
      <div className={`banner ${g.viavel ? "banner-bom" : "banner-ruim"}`}>
        <span className="banner-rot">τ recomendado (maior intervalo viável)</span>
        <span className="banner-val">{fmt(g.tau_recomendado, 4)} h</span>
        <span className="banner-sub">
          Cmin,ss = {fmt(g.cmin_ss)} mg/L · Cmax,ss = {fmt(g.cmax_ss)} mg/L · acúmulo R = {fmt(g.acumulo, 3)}
        </span>
        {pratico != null && pratico !== g.tau_recomendado && (
          <span className="banner-sub">
            Horário prático mais próximo dentro da janela: <strong>{fmt(pratico, 3)} h</strong>
            {g.pratico_cmin_ss != null && <> (Cmin,ss = {fmt(g.pratico_cmin_ss)}; Cmax,ss = {fmt(g.pratico_cmax_ss)} mg/L)</>}
          </span>
        )}
        {pratico == null && <span className="banner-sub">Nenhum horário prático (6, 8, 12, 24 h…) cabe na janela; use o τ exato.</span>}
        {entrada?.modo === "multipla" && <span className="banner-sub">Tabela de decisão completa em “Como a solução foi escolhida”.</span>}
      </div>
    );
  }
  return (
    <div className={`banner ${g.viavel ? "banner-bom" : "banner-ruim"}`}>
      <span className="banner-rot">Esquema avaliado (τ informado)</span>
      <span className="banner-val">τ = {fmt(g.tau_avaliado)} h</span>
      <span className="banner-sub">
        Eficácia: <strong>{g.atende_eficacia ? "atende" : "NÃO atende"}</strong> · Segurança:{" "}
        <strong>{g.atende_seguranca ? "atende" : "NÃO atende"}</strong>
      </span>
      <span className="banner-sub">Cmin,ss = {fmt(g.cmin_ss)} mg/L · Cmax,ss = {fmt(g.cmax_ss)} mg/L</span>
    </div>
  );
}

function Sensibilidade({ s }) {
  if (!s || !s.parametros) return null;
  const nomes = Object.keys(s.parametros);
  let top = null;
  nomes.forEach((n) => {
    const e = s.parametros[n].elasticidade_cmin_ss;
    if (e != null && (top === null || Math.abs(e) > Math.abs(s.parametros[top].elasticidade_cmin_ss))) top = n;
  });
  const rotulo = { ke: "ke (1/h)", ka: "ka (1/h)", V: "V (L)", CL: "CL (L/h)" };
  return (
    <Card titulo="Sensibilidade do resultado aos parâmetros do paciente">
      <p className="nota">
        Derivadas parciais calculadas simbolicamente (SymPy) no τ avaliado. Elasticidade = variação percentual de
        Cmax,ss ou Cmin,ss para cada +1% no parâmetro.
      </p>
      <div className="tabela-rolagem">
        <table className="tabela">
          <thead>
            <tr>
              <th>Parâmetro</th><th>Valor</th><th>∂Cmax,ss/∂p</th><th>∂Cmin,ss/∂p</th>
              <th>Elast. Cmax,ss</th><th>Elast. Cmin,ss</th><th>∂τ*/∂p</th>
            </tr>
          </thead>
          <tbody>
            {nomes.map((n) => {
              const p = s.parametros[n];
              return (
                <tr key={n} className={n === top ? "destaque" : ""}>
                  <td>{rotulo[n] || n}</td>
                  <td>{fmt(p.valor)}</td>
                  <td>{fmt(p.d_cmax_ss)}</td>
                  <td>{fmt(p.d_cmin_ss)}</td>
                  <td>{fmt(p.elasticidade_cmax_ss, 3)}</td>
                  <td>{fmt(p.elasticidade_cmin_ss, 3)}</td>
                  <td>{p.d_tau == null ? "—" : fmt(p.d_tau)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      {top && (
        <p>
          Parâmetro que mais afeta o vale (Cmin,ss): <strong>{rotulo[top]}</strong>. Um aumento de 1% nele altera o vale em
          cerca de <strong>{fmt(s.parametros[top].elasticidade_cmin_ss, 3)}%</strong>
          {s.parametros[top].d_tau != null && <>, e desloca o τ ótimo em {fmt(s.parametros[top].d_tau)} h por unidade do parâmetro</>}.
        </p>
      )}
    </Card>
  );
}

/** Seção exigida pelo enunciado: ponto ótimo + justificativa matemática. */
function ComoFoiEscolhida({ r, farmaco }) {
  const g = r.regime;
  const d = r.dose_unica;
  const cef = farmaco?.c_eficaz;
  const ctox = farmaco?.c_toxica;
  const linhas = (r.justificativa || "").split("\n").filter(Boolean);
  return (
    <Card titulo="Como a solução foi escolhida" className="como">
      {g ? (
        <>
      <h4>Problema de otimização</h4>
      <p>
        Queremos o <strong>maior intervalo τ</strong> entre doses (menos tomadas por dia) que mantenha o paciente na
        janela terapêutica no estado estacionário:
      </p>
      <p className="formula">
        maximizar τ &nbsp; sujeito a &nbsp; Cmin,ss(τ) ≥ C_eficaz{cef != null && <> = {fmt(cef)} mg/L</>} &nbsp; e &nbsp;
        Cmax,ss(τ) ≤ C_tóxica{ctox != null && <> = {fmt(ctox)} mg/L</>}, &nbsp; τ ∈ [1; 48] h
      </p>

        </>
      ) : (
        <p>Em dose única não há intervalo τ a otimizar: o sistema localiza o pico (Tmax e Cmax) pelo critério da derivada e compara com os limiares eficaz e tóxico.</p>
      )}

      {g && g.tau_recomendado != null && (
        <>
          <h4>Ponto ótimo</h4>
          <div className="metricas">
            <Metrica rotulo="τ* (ponto ótimo)" valor={fmt(g.tau_recomendado, 5)} unidade="h" />
            <Metrica rotulo="f(τ*) = Cmin,ss" valor={fmt(g.cmin_ss, 5)} unidade="mg/L" dica="Valor da função no ponto ótimo" />
            <Metrica rotulo="Cmax,ss(τ*)" valor={fmt(g.cmax_ss, 5)} unidade="mg/L" />
            <Metrica rotulo="Restrição ativa" valor={g.restricao_ativa === "cmin_ss" ? "vale (Cmin,ss)" : fmt(g.restricao_ativa)} />
          </div>
          <h4>Janela viável de τ</h4>
          <p className="nota">
            O vale impõe τ ≤ {fmt(g.tau_a_maximo_pelo_vale)} h e o pico impõe τ ≥ {fmt(g.tau_b_minimo_pelo_pico)} h. A faixa
            azul é a janela viável; a linha marca o τ escolhido.
          </p>
          <JanelaTau tauB={g.tau_b_minimo_pelo_pico} tauA={g.tau_a_maximo_pelo_vale} tau={g.tau_recomendado} />
        </>
      )}

      {g && g.tau_recomendado == null && g.cmax_ss == null && (
        <Aviso tipo="erro">
          A janela é inviável (τ mínimo pelo pico = {fmt(g.tau_b_minimo_pelo_pico)} h; τ máximo pelo vale ={" "}
          {fmt(g.tau_a_maximo_pelo_vale)} h): nenhum τ é recomendado.
        </Aviso>
      )}

      <h4>Critério da derivada</h4>
      <ul className="criterios">
        <li>
          <strong>Dose única:</strong> dC/dt = 0 em Tmax = {fmt(d?.tmax)} h. A segunda derivada ali vale{" "}
          {fmt(d?.segunda_derivada)} (&lt; 0), então Tmax é um <strong>máximo local</strong>, com Cmax = {fmt(d?.cmax)} mg/L.
        </li>
        {g && g.tau_recomendado != null && (
          <li>
            <strong>Múltiplas doses:</strong> como Cmin,ss(τ) é decrescente (f′(τ) &lt; 0), não existe ponto crítico no
            interior do domínio. O maior τ viável fica na <strong>borda da restrição</strong>, onde Cmin,ss(τ) = C_eficaz.
          </li>
        )}
      </ul>

      {linhas.length > 0 && (
        <>
          <h4>Passo a passo calculado pelo sistema</h4>
          <ol className="passos">
            {linhas.map((l, i) => <li key={i}>{l.replace(/^\d+\)\s*/, "")}</li>)}
          </ol>
        </>
      )}
    </Card>
  );
}

export default function ResultadoView({ resultado: r, farmaco, entrada }) {
  const [vista, setVista] = useState("inicio");
  const g = r.regime;
  const linhasLimiar = [];
  if (farmaco?.c_eficaz != null) linhasLimiar.push({ y: Number(farmaco.c_eficaz), rotulo: "C eficaz", cor: "#1b873f" });
  if (farmaco?.c_toxica != null) linhasLimiar.push({ y: Number(farmaco.c_toxica), rotulo: "C tóxica", cor: "#c0392b", destacarAcima: true });

  const temSS = Array.isArray(r.curva_ss) && r.curva_ss.length > 0;
  const serie = vista === "ss" && temSS
    ? [{ nome: "Estado estacionário (1 intervalo)", pontos: r.curva_ss, cor: "#0b6e8a" }]
    : [{ nome: entrada?.modo === "unica" ? "Dose única" : "Início do tratamento", pontos: r.curva || [], cor: "#0b6e8a" }];

  return (
    <div className="resultado">
      <div className="resultado-topo">
        <h2>{r.drug_nome}</h2>
        <span className="chip">cálculo #{r.id}</span>
        {r.criado_em && <span className="chip">{fmtData(r.criado_em)}</span>}
        {r.versao_modelo && <span className="chip">modelo {r.versao_modelo}</span>}
      </div>

      {entrada && (
        <p className="entrada-resumo">
          Dose {fmt(entrada.dose_mg)} mg · {fmt(entrada.peso_kg)} kg · {fmt(entrada.idade)} anos · sexo {entrada.sexo} ·
          creatinina {fmt(entrada.creatinina_mg_dl)} mg/dL · {entrada.modo === "unica" ? "dose única" : "múltiplas doses"}
          {entrada.tau_h != null && <> · τ informado {fmt(entrada.tau_h)} h</>}
          {entrada.n_doses != null && <> · {entrada.n_doses} doses</>}
        </p>
      )}

      <Banner r={r} entrada={entrada} />

      <AlertaToxicidade r={r} farmaco={farmaco} entrada={entrada} />

      {r.avisos && r.avisos.length > 0 && (
        <Aviso tipo="aviso">
          <strong>Avisos</strong>
          <ul>{r.avisos.map((a, i) => <li key={i}>{a}</li>)}</ul>
        </Aviso>
      )}

      <div className="grade-cards">
        <Card titulo="Paciente (modelo individualizado)">
          <div className="metricas">
            <Metrica rotulo="TFG (Cockcroft-Gault)" valor={fmt(r.paciente?.tfg)} unidade="mL/min" />
            <Metrica rotulo="Volume V" valor={fmt(r.paciente?.V)} unidade="L" />
            <Metrica rotulo="Clearance CL" valor={fmt(r.paciente?.CL)} unidade="L/h" />
            <Metrica rotulo="ke" valor={fmt(r.paciente?.ke)} unidade="1/h" />
            <Metrica rotulo="Meia-vida" valor={fmt(r.paciente?.t_half)} unidade="h" />
          </div>
        </Card>
        <Card titulo="Dose única">
          <div className="metricas">
            <Metrica rotulo="Tmax" valor={fmt(r.dose_unica?.tmax)} unidade="h" />
            <Metrica rotulo="Cmax" valor={fmt(r.dose_unica?.cmax)} unidade="mg/L" />
            <Metrica rotulo="AUC" valor={fmt(r.dose_unica?.auc)} unidade="mg·h/L" />
          </div>
        </Card>
        {g && g.cmax_ss != null && (
          <Card titulo="Estado estacionário">
            <div className="metricas">
              <Metrica rotulo="Cmax,ss" valor={fmt(g.cmax_ss)} unidade="mg/L" />
              <Metrica rotulo="Cmin,ss" valor={fmt(g.cmin_ss)} unidade="mg/L" />
              <Metrica rotulo="Tmax,ss" valor={fmt(g.tmax_ss)} unidade="h" />
              <Metrica rotulo="Acúmulo R" valor={fmt(g.acumulo, 3)} />
              {g.cmax_n != null && <Metrica rotulo={`Cmax após ${g.n_doses} doses`} valor={fmt(g.cmax_n)} unidade="mg/L" />}
            </div>
          </Card>
        )}
      </div>

      <Card titulo="Curva de concentração plasmática">
        {temSS && (
          <div className="abas-mini" role="tablist">
            <button role="tab" aria-selected={vista === "inicio"} className={vista === "inicio" ? "ativa" : ""} onClick={() => setVista("inicio")}>
              Início do tratamento
            </button>
            <button role="tab" aria-selected={vista === "ss"} className={vista === "ss" ? "ativa" : ""} onClick={() => setVista("ss")}>
              Estado estacionário
            </button>
          </div>
        )}
        <PkChart series={serie} linhas={linhasLimiar} />
      </Card>

      <ComoFoiEscolhida r={r} farmaco={farmaco} />

      <Sensibilidade s={r.sensibilidade} />

      {r.hipoteses && r.hipoteses.length > 0 && (
        <Card titulo="Hipóteses do modelo e limites">
          <ul>{r.hipoteses.map((h, i) => <li key={i}>{h}</li>)}</ul>
          <p className="nota">Ferramenta acadêmica: os parâmetros do catálogo são ilustrativos e não substituem avaliação clínica.</p>
        </Card>
      )}
    </div>
  );
}
