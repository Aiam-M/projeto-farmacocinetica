import React, { useMemo, useState } from "react";
import { fmt, ticks } from "../format.js";

const W = 820;
const H = 400;
const M = { t: 16, r: 18, b: 46, l: 70 };

/**
 * Gráfico de concentração x tempo em SVG puro (sem biblioteca).
 * series: [{ nome, pontos: [{t, c}], cor }]
 * linhas: [{ y, rotulo, cor }]  (limiares C_eficaz e C_tóxica)
 */
export default function PkChart({ series, linhas = [] }) {
  const [ajustar, setAjustar] = useState(false);
  const [hover, setHover] = useState(null);

  const { xmax, ymax } = useMemo(() => {
    let xm = 0;
    let ym = 0;
    series.forEach((s) =>
      s.pontos.forEach((p) => {
        if (p.t > xm) xm = p.t;
        if (p.c > ym) ym = p.c;
      })
    );
    if (!ajustar) linhas.forEach((l) => { if (l.y > ym) ym = l.y; });
    return { xmax: xm || 1, ymax: (ym || 1) * 1.08 };
  }, [series, linhas, ajustar]);

  const sx = (t) => M.l + (t / xmax) * (W - M.l - M.r);
  const sy = (c) => H - M.b - (c / ymax) * (H - M.t - M.b);

  const caminho = (pts) =>
    pts.map((p, i) => `${i ? "L" : "M"}${sx(p.t).toFixed(1)},${sy(p.c).toFixed(1)}`).join(" ");

  function aoMover(e) {
    const base = series[0]?.pontos;
    if (!base || base.length === 0) return;
    const r = e.currentTarget.getBoundingClientRect();
    const px = ((e.clientX - r.left) / r.width) * W;
    const t = ((px - M.l) / (W - M.l - M.r)) * xmax;
    let melhor = 0;
    let dmin = Infinity;
    base.forEach((p, i) => {
      const d = Math.abs(p.t - t);
      if (d < dmin) { dmin = d; melhor = i; }
    });
    setHover(melhor);
  }

  const xt = ticks(0, xmax, 8);
  const yt = ticks(0, ymax, 6);
  const ponto = hover !== null ? series[0]?.pontos[hover] : null;
  const ladoEsq = ponto ? sx(ponto.t) > W * 0.65 : false;

  return (
    <div className="grafico">
      <svg
        viewBox={`0 0 ${W} ${H}`}
        role="img"
        aria-label="Gráfico da concentração plasmática ao longo do tempo"
        onMouseMove={aoMover}
        onMouseLeave={() => setHover(null)}
      >
        {yt.map((v) => (
          <g key={"y" + v}>
            <line x1={M.l} x2={W - M.r} y1={sy(v)} y2={sy(v)} className="grade" />
            <text x={M.l - 8} y={sy(v) + 4} textAnchor="end" className="eixo-txt">{fmt(v, 3)}</text>
          </g>
        ))}
        {xt.map((v) => (
          <g key={"x" + v}>
            <line x1={sx(v)} x2={sx(v)} y1={M.t} y2={H - M.b} className="grade" />
            <text x={sx(v)} y={H - M.b + 18} textAnchor="middle" className="eixo-txt">{fmt(v, 3)}</text>
          </g>
        ))}
        <line x1={M.l} x2={W - M.r} y1={H - M.b} y2={H - M.b} className="eixo" />
        <line x1={M.l} x2={M.l} y1={M.t} y2={H - M.b} className="eixo" />
        <text x={(M.l + W - M.r) / 2} y={H - 8} textAnchor="middle" className="eixo-rot">Tempo (h)</text>
        <text transform={`translate(16 ${(M.t + H - M.b) / 2}) rotate(-90)`} textAnchor="middle" className="eixo-rot">
          Concentração (mg/L)
        </text>

        {linhas.map((l) =>
          l.y <= ymax ? (
            <g key={l.rotulo}>
              <line x1={M.l} x2={W - M.r} y1={sy(l.y)} y2={sy(l.y)} stroke={l.cor} strokeWidth="1.6" strokeDasharray="7 5" />
              <text x={W - M.r - 4} y={sy(l.y) - 5} textAnchor="end" fill={l.cor} className="linha-rot">
                {l.rotulo} = {fmt(l.y, 3)}
              </text>
            </g>
          ) : null
        )}

        {series.map((s) => (
          <path key={s.nome} d={caminho(s.pontos)} fill="none" stroke={s.cor} strokeWidth="2.4" strokeLinejoin="round" />
        ))}

        {linhas.filter((l) => l.destacarAcima).map((l) =>
          series.map((sr) => {
            // trechos da curva acima do limiar, em vermelho
            const runs = [];
            let atual = [];
            sr.pontos.forEach((p) => {
              if (p.c > l.y) atual.push(p);
              else if (atual.length) { runs.push(atual); atual = []; }
            });
            if (atual.length) runs.push(atual);
            return runs.map((run, i) => (
              <path key={`${sr.nome}-${l.rotulo}-${i}`} d={caminho(run)} fill="none" stroke={l.cor} strokeWidth="3.6" strokeLinejoin="round" />
            ));
          })
        )}

        {ponto && (
          <g pointerEvents="none">
            <line x1={sx(ponto.t)} x2={sx(ponto.t)} y1={M.t} y2={H - M.b} className="mira" />
            <circle cx={sx(ponto.t)} cy={sy(ponto.c)} r="4.5" fill={series[0].cor} stroke="#fff" strokeWidth="1.5" />
            <g transform={`translate(${ladoEsq ? sx(ponto.t) - 138 : sx(ponto.t) + 10} ${M.t + 6})`}>
              <rect width="128" height="40" rx="6" className="tip-fundo" />
              <text x="8" y="16" className="tip-txt">t = {fmt(ponto.t, 4)} h</text>
              <text x="8" y="32" className="tip-txt">C = {fmt(ponto.c, 4)} mg/L</text>
            </g>
          </g>
        )}
      </svg>

      <div className="grafico-legenda">
        {series.map((s) => (
          <span key={s.nome}><i style={{ background: s.cor }} />{s.nome}</span>
        ))}
        {linhas.map((l) => (
          <span key={l.rotulo}><i className="tracejado" style={{ borderColor: l.cor }} />{l.rotulo}{l.y > ymax ? " (fora da escala)" : ""}</span>
        ))}
        {linhas.some((l) => l.destacarAcima) && (
          <span><i style={{ background: "#c0392b", height: 4 }} />trecho acima do limite tóxico</span>
        )}
        {linhas.length > 0 && (
          <label className="check">
            <input type="checkbox" checked={ajustar} onChange={(e) => setAjustar(e.target.checked)} />
            ajustar escala à curva
          </label>
        )}
      </div>
    </div>
  );
}
