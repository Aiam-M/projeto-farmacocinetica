import React, { useState } from "react";
import { atualizarFarmaco, criarFarmaco } from "../api.js";
import { ErrorBox } from "./ui.jsx";

const NUMERICOS = [
  ["f", "Biodisponibilidade F (0–1)", "fração absorvida"],
  ["v_ref", "Volume de distribuição V_ref (L)", "para o peso de referência"],
  ["peso_ref", "Peso de referência (kg)", "padrão 70"],
  ["cl_ref", "Clearance CL_ref (L/h)", ""],
  ["fe", "Fração de eliminação renal fe (0–1)", ""],
  ["tfg_ref", "TFG de referência (mL/min)", "da população do estudo"],
  ["ka", "Constante de absorção ka (1/h)", ""],
  ["c_eficaz", "Concentração eficaz mínima (mg/L)", ""],
  ["c_toxica", "Concentração tóxica (mg/L)", ""],
];

const texto = (v) => (v === null || v === undefined ? "" : String(v));
const numero = (v) => (v === "" ? null : Number(String(v).replace(",", ".")));

/** Formulário de cadastro/edição. `farmaco` = null para novo. */
export default function FarmacoForm({ farmaco, onSalvo, onCancelar }) {
  const editando = !!farmaco;
  const [v, setV] = useState(() => ({
    nome: texto(farmaco?.nome),
    via: texto(farmaco?.via) || "oral",
    ka_metodo: texto(farmaco?.ka_metodo),
    ...Object.fromEntries(NUMERICOS.map(([k]) => [k, texto(farmaco?.[k]) || (k === "peso_ref" && !editando ? "70" : "")])),
  }));
  const [erro, setErro] = useState(null);
  const [salvando, setSalvando] = useState(false);
  const [local, setLocal] = useState({});

  const set = (k) => (e) => setV((x) => ({ ...x, [k]: e.target.value }));

  async function salvar(e) {
    e.preventDefault();
    const problemas = {};
    if (!v.nome.trim()) problemas.nome = "O nome é obrigatório.";
    NUMERICOS.forEach(([k, rot]) => {
      if (v[k] !== "" && Number.isNaN(numero(v[k]))) problemas[k] = `${rot}: número inválido.`;
    });
    if (v.f !== "" && !(numero(v.f) > 0 && numero(v.f) <= 1)) problemas.f = "F deve estar em (0, 1].";
    if (v.fe !== "" && !(numero(v.fe) >= 0 && numero(v.fe) <= 1)) problemas.fe = "fe deve estar entre 0 e 1.";
    setLocal(problemas);
    if (Object.keys(problemas).length) return;

    const corpo = {
      nome: v.nome.trim(),
      via: v.via.trim() || "oral",
      ka_metodo: v.ka_metodo || null,
      origem: farmaco?.origem || "manual",
      // as fontes não são editadas aqui: são reenviadas para não se perderem
      fontes: farmaco?.fontes || [],
      ...Object.fromEntries(NUMERICOS.map(([k]) => [k, numero(v[k])])),
    };
    setSalvando(true);
    setErro(null);
    try {
      const salvo = editando ? await atualizarFarmaco(farmaco.id, corpo) : await criarFarmaco(corpo);
      onSalvo(salvo);
    } catch (err) {
      setErro(err);
    } finally {
      setSalvando(false);
    }
  }

  return (
    <form className="card form" onSubmit={salvar} noValidate>
      <h3>{editando ? `Editar ${farmaco.nome}` : "Novo fármaco"}</h3>
      <p className="nota">
        Só o nome é obrigatório. Um fármaco só pode ser usado em cálculos quando todos os parâmetros estiverem preenchidos
        (“completo”).
      </p>
      <ErrorBox error={erro} onClose={() => setErro(null)} />
      <div className="grade-form">
        <div className={`campo ${local.nome ? "campo-erro" : ""}`}>
          <label htmlFor="f-nome">Nome</label>
          <input id="f-nome" value={v.nome} onChange={set("nome")} />
          {local.nome && <small className="msg-erro">{local.nome}</small>}
        </div>
        <div className="campo">
          <label htmlFor="f-via">Via</label>
          <input id="f-via" value={v.via} onChange={set("via")} />
        </div>
        {NUMERICOS.map(([k, rot, dica]) => (
          <div key={k} className={`campo ${local[k] ? "campo-erro" : ""}`}>
            <label htmlFor={`f-${k}`}>{rot}</label>
            <input id={`f-${k}`} inputMode="decimal" value={v[k]} onChange={set(k)} />
            {local[k] ? <small className="msg-erro">{local[k]}</small> : dica && <small>{dica}</small>}
          </div>
        ))}
        <div className="campo">
          <label htmlFor="f-kam">Origem do ka</label>
          <select id="f-kam" value={v.ka_metodo} onChange={set("ka_metodo")}>
            <option value="">—</option>
            <option value="publicado">publicado</option>
            <option value="estimado">estimado</option>
          </select>
        </div>
      </div>
      <div className="acoes">
        <button className="btn" type="submit" disabled={salvando}>{salvando ? "Salvando…" : "Salvar"}</button>
        <button className="btn btn-sec" type="button" onClick={onCancelar}>Cancelar</button>
      </div>
    </form>
  );
}
