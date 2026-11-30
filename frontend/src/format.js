// Formatação de números em pt-BR.
export function fmt(x, sig = 4) {
  if (x === null || x === undefined || Number.isNaN(x)) return "—";
  if (typeof x !== "number") return String(x);
  if (x === 0) return "0";
  const abs = Math.abs(x);
  if (abs < 1e-6 || abs >= 1e9) return x.toExponential(Math.max(sig - 1, 1)).replace(".", ",");
  return x.toLocaleString("pt-BR", { maximumSignificantDigits: sig });
}

export function fmtData(iso) {
  if (!iso) return "—";
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString("pt-BR");
}

/** Escolhe ~n marcas "bonitas" entre lo e hi. */
export function ticks(lo, hi, n = 6) {
  if (!(hi > lo)) return [lo];
  const bruto = (hi - lo) / n;
  const mag = Math.pow(10, Math.floor(Math.log10(bruto)));
  const f = bruto / mag;
  const passo = (f < 1.5 ? 1 : f < 3 ? 2 : f < 7 ? 5 : 10) * mag;
  const out = [];
  for (let v = Math.ceil(lo / passo) * passo; v <= hi + passo * 1e-9; v += passo) {
    out.push(Math.round(v / passo) * passo);
  }
  return out;
}
