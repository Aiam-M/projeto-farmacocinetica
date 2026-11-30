import React, { useEffect, useState } from "react";
import { calcular, listarFarmacos, obterFarmaco } from "../api.js";
import { ErrorBox, Aviso, Carregando } from "./ui.jsx";
import ResultadoView from "./ResultadoView.jsx";

// Faixas aceitas pelo backend (fora delas a API devolve 422).
const FAIXAS = {
  peso_kg: { min: 2, max: 300, rotulo: "Peso", un: "kg" },
  idade: { min: 0, max: 120, rotulo: "Idade", un: "anos" },
  creatinina_mg_dl: { min: 0.2, max: 15, rotulo: "Creatinina sérica", un: "mg/dL" },
  tau_h: { min: 1, max: 48, rotulo: "τ", un: "h" },
};

// Pacientes de exemplo (personas) para a demonstração.
const EXEMPLOS = [
  { nome: "Adulto saudável", dose_mg: "500", peso_kg: "70", idade: "35", sexo: "M", creatinina_mg_dl: "0.9" },
  { nome: "Idosa, função renal reduzida", dose_mg: "500", peso_kg: "58", idade: "78", sexo: "F", creatinina_mg_dl: "1.6" },
  { nome: "Adulto obeso", dose_mg: "500", peso_kg: "120", idade: "52", sexo: "M", creatinina_mg_dl: "1.1" },
];

const VAZIO = {
  drug_id: "", dose_mg: "", peso_kg: "", idade: "", sexo: "M", creatinina_mg_dl: "",
  modo: "multipla", n_doses: "", tau_h: "",
};

const num = (v) => (v === "" || v === null ? null : Number(String(v).replace(",", ".")));

function validar(f) {
  const erros = {};
  if (!f.drug_id) erros.drug_id = "Escolha um fármaco.";
  const dose = num(f.dose_mg);
  if (dose === null || Number.isNaN(dose) || dose <= 0) erros.dose_mg = "Informe uma dose maior que zero (mg).";
  Object.entries(FAIXAS).forEach(([campo, fx]) => {
    if (campo === "tau_h" && (f.modo === "unica" || f.tau_h === "")) return;
    const v = num(f[campo]);
    if (v === null || Number.isNaN(v)) erros[campo] = `${fx.rotulo}: informe um número.`;
    else if (v < fx.min || v > fx.max) erros[campo] = `${fx.rotulo} deve estar entre ${fx.min} e ${fx.max} ${fx.un}.`;
  });
  if (f.modo === "multipla" && f.n_doses !== "") {
    const n = num(f.n_doses);
    if (!Number.isInteger(n) || n < 1) erros.n_doses = "Número de doses deve ser um inteiro ≥ 1.";
  }
  return erros;
}

function Campo({ id, rotulo, erro, dica, children }) {
  return (
    <div className={`campo ${erro ? "campo-erro" : ""}`}>
      <label htmlFor={id}>{rotulo}</label>
      {children}
      {dica && !erro && <small>{dica}</small>}
      {erro && <small className="msg-erro">{erro}</small>}
    </div>
  );
}

export default function CalculoPage() {
  const [farmacos, setFarmacos] = useState(null);
  const [form, setForm] = useState(VAZIO);
  const [erros, setErros] = useState({});
  const [enviando, setEnviando] = useState(false);
  const [erroApi, setErroApi] = useState(null);
  const [saida, setSaida] = useState(null); // { resultado, farmaco, entrada }

  useEffect(() => {
    listarFarmacos({ completo: true })
      .then((l) => {
        setFarmacos(l);
        if (l.length > 0) setForm((f) => ({ ...f, drug_id: f.drug_id || String(l[0].id) }));
      })
      .catch((e) => { setErroApi(e); setFarmacos([]); });
  }, []);

  const set = (campo) => (e) => {
    setForm((f) => ({ ...f, [campo]: e.target.value }));
    setErros((x) => ({ ...x, [campo]: undefined }));
  };

  function aplicarExemplo(ex) {
    const { nome: _nome, ...dados } = ex;
    setForm((f) => ({ ...f, ...dados }));
    setErros({});
  }

  async function enviar(e) {
    e.preventDefault();
    const v = validar(form);
    setErros(v);
    if (Object.keys(v).length > 0) return;
    const multipla = form.modo === "multipla";
    const entrada = {
      drug_id: Number(form.drug_id),
      dose_mg: num(form.dose_mg),
      peso_kg: num(form.peso_kg),
      idade: num(form.idade),
      sexo: form.sexo,
      creatinina_mg_dl: num(form.creatinina_mg_dl),
      modo: form.modo,
      n_doses: multipla && form.n_doses !== "" ? num(form.n_doses) : null,
      tau_h: multipla && form.tau_h !== "" ? num(form.tau_h) : null,
    };
    setEnviando(true);
    setErroApi(null);
    try {
      const resultado = await calcular(entrada);
      const farmaco = await obterFarmaco(entrada.drug_id).catch(() => null);
      setSaida({ resultado, farmaco, entrada });
      setTimeout(() => document.getElementById("resultado-calculo")?.scrollIntoView({ behavior: "smooth" }), 50);
    } catch (err) {
      setErroApi(err);
      setSaida(null);
    } finally {
      setEnviando(false);
    }
  }

  return (
    <div>
      <div className="intro">
        <h2>Calcular o intervalo entre doses</h2>
        <p>
          Informe o paciente e a dose. O sistema ajusta volume e clearance ao peso e à função renal, e recomenda o
          <strong> maior intervalo τ</strong> que mantém a concentração entre o nível eficaz e o tóxico.
        </p>
      </div>

      <ErrorBox error={erroApi} onClose={() => setErroApi(null)} />

      {farmacos === null && <Carregando texto="Carregando fármacos…" />}
      {farmacos && farmacos.length === 0 && !erroApi && (
        <Aviso tipo="aviso">Nenhum fármaco completo no catálogo. Cadastre ou importe um na aba “Fármacos”.</Aviso>
      )}

      <form onSubmit={enviar} noValidate className="card form">
        <div className="exemplos">
          <span>Paciente de exemplo:</span>
          {EXEMPLOS.map((ex) => (
            <button type="button" key={ex.nome} className="btn btn-sec" onClick={() => aplicarExemplo(ex)}>
              {ex.nome}
            </button>
          ))}
        </div>

        <div className="grade-form">
          <Campo id="drug" rotulo="Fármaco" erro={erros.drug_id}>
            <select id="drug" value={form.drug_id} onChange={set("drug_id")}>
              <option value="">Selecione…</option>
              {(farmacos || []).map((d) => (
                <option key={d.id} value={d.id}>{d.nome}</option>
              ))}
            </select>
          </Campo>
          <Campo id="dose" rotulo="Dose por tomada (mg)" erro={erros.dose_mg}>
            <input id="dose" inputMode="decimal" value={form.dose_mg} onChange={set("dose_mg")} placeholder="ex.: 500" />
          </Campo>
          <Campo id="peso" rotulo="Peso (kg)" erro={erros.peso_kg} dica="2 a 300 kg">
            <input id="peso" inputMode="decimal" value={form.peso_kg} onChange={set("peso_kg")} placeholder="ex.: 70" />
          </Campo>
          <Campo id="idade" rotulo="Idade (anos)" erro={erros.idade} dica="0 a 120 anos">
            <input id="idade" inputMode="decimal" value={form.idade} onChange={set("idade")} placeholder="ex.: 45" />
          </Campo>
          <Campo id="sexo" rotulo="Sexo">
            <select id="sexo" value={form.sexo} onChange={set("sexo")}>
              <option value="M">Masculino</option>
              <option value="F">Feminino</option>
            </select>
          </Campo>
          <Campo id="creat" rotulo="Creatinina sérica (mg/dL)" erro={erros.creatinina_mg_dl} dica="0,2 a 15 mg/dL">
            <input id="creat" inputMode="decimal" value={form.creatinina_mg_dl} onChange={set("creatinina_mg_dl")} placeholder="ex.: 1,0" />
          </Campo>
          <Campo id="modo" rotulo="Modo">
            <select id="modo" value={form.modo} onChange={set("modo")}>
              <option value="multipla">Múltiplas doses (recomendar τ)</option>
              <option value="unica">Dose única</option>
            </select>
          </Campo>
          {form.modo === "multipla" && (
            <>
              <Campo id="tau" rotulo="τ a avaliar (h) — opcional" erro={erros.tau_h} dica="Deixe vazio para o sistema recomendar (1 a 48 h)">
                <input id="tau" inputMode="decimal" value={form.tau_h} onChange={set("tau_h")} placeholder="vazio = recomendar" />
              </Campo>
              <Campo id="ndoses" rotulo="Nº de doses na curva — opcional" erro={erros.n_doses} dica="Só afeta o gráfico">
                <input id="ndoses" inputMode="numeric" value={form.n_doses} onChange={set("n_doses")} placeholder="ex.: 6" />
              </Campo>
            </>
          )}
        </div>

        <div className="acoes">
          <button className="btn" type="submit" disabled={enviando || !farmacos || farmacos.length === 0}>
            {enviando ? "Calculando…" : "Calcular"}
          </button>
          <button type="button" className="btn btn-sec" onClick={() => { setForm({ ...VAZIO, drug_id: form.drug_id }); setErros({}); setSaida(null); }}>
            Limpar
          </button>
        </div>
      </form>

      {saida && (
        <div id="resultado-calculo">
          <ResultadoView resultado={saida.resultado} farmaco={saida.farmaco} entrada={saida.entrada} />
        </div>
      )}
    </div>
  );
}
