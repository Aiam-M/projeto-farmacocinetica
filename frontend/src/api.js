// Cliente da API do backend (Spring Boot, JSON em snake_case).
export const API_URL = (import.meta.env.VITE_API_URL || "http://localhost:8080").replace(/\/$/, "");

/** Erro padronizado: status HTTP (0 = sem resposta), mensagem e lista de detalhes. */
export class ApiError extends Error {
  constructor(status, mensagem, detalhes = [], extra = null) {
    super(mensagem);
    this.status = status;
    this.detalhes = detalhes;
    this.extra = extra;
  }
}

async function request(path, { method = "GET", body, headers = {}, raw = false } = {}) {
  let resp;
  try {
    resp = await fetch(API_URL + path, {
      method,
      headers: { Accept: "application/json", ...headers },
      body,
    });
  } catch {
    throw new ApiError(
      0,
      `Não consegui falar com o backend em ${API_URL}. Ele está rodando?`,
      ["Suba a API (porta 8080) e o pk-service (porta 8000), por exemplo com docker compose up."]
    );
  }
  if (resp.status === 204) return null;
  const texto = await resp.text();
  let dados = null;
  try {
    dados = texto ? JSON.parse(texto) : null;
  } catch {
    dados = null;
  }
  if (!resp.ok) {
    throw new ApiError(
      resp.status,
      (dados && dados.mensagem) || `Erro ${resp.status} ao chamar ${path}`,
      (dados && dados.detalhes) || [],
      dados && dados.extra
    );
  }
  return raw ? texto : dados;
}

const json = (obj) => ({
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify(obj),
});

// ---- Fármacos
export const listarFarmacos = ({ q = "", completo } = {}) => {
  const p = new URLSearchParams();
  if (q.trim()) p.set("q", q.trim());
  if (completo !== undefined) p.set("completo", String(completo));
  const qs = p.toString();
  return request("/api/drugs" + (qs ? "?" + qs : ""));
};
export const obterFarmaco = (id) => request(`/api/drugs/${id}`);
export const criarFarmaco = (d) => request("/api/drugs", { method: "POST", ...json(d) });
export const atualizarFarmaco = (id, d) => request(`/api/drugs/${id}`, { method: "PUT", ...json(d) });
export const removerFarmaco = (id) => request(`/api/drugs/${id}`, { method: "DELETE" });
export const importarFarmacos = (texto, ehCsv) =>
  request("/api/drugs/import", {
    method: "POST",
    headers: { "Content-Type": ehCsv ? "text/csv" : "application/json" },
    body: texto,
  });
export const urlExportacao = (formato) => `${API_URL}/api/drugs/export?formato=${formato}`;

// ---- Cálculos
export const calcular = (entrada) => request("/api/calculos", { method: "POST", ...json(entrada) });
export const listarCalculos = ({ drugId, page = 0, size = 20 } = {}) => {
  const p = new URLSearchParams({ page: String(page), size: String(size) });
  if (drugId) p.set("drug_id", String(drugId));
  return request("/api/calculos?" + p.toString());
};
export const obterCalculo = (id) => request(`/api/calculos/${id}`);
