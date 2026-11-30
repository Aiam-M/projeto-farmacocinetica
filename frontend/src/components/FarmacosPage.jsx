import React, { useCallback, useEffect, useState } from "react";
import {
  importarFarmacos, listarFarmacos, obterFarmaco, removerFarmaco, urlExportacao,
} from "../api.js";
import { Aviso, Card, Carregando, ErrorBox } from "./ui.jsx";
import FarmacoForm from "./FarmacoForm.jsx";
import { fmt } from "../format.js";

const PARAMS = [
  ["f", "F"], ["v_ref", "V_ref (L)"], ["peso_ref", "Peso ref. (kg)"], ["cl_ref", "CL_ref (L/h)"],
  ["fe", "fe"], ["tfg_ref", "TFG ref. (mL/min)"], ["ka", "ka (1/h)"], ["c_eficaz", "C eficaz (mg/L)"], ["c_toxica", "C tóxica (mg/L)"],
];

function Detalhe({ id }) {
  const [d, setD] = useState(null);
  const [erro, setErro] = useState(null);
  useEffect(() => {
    obterFarmaco(id).then(setD).catch(setErro);
  }, [id]);
  if (erro) return <ErrorBox error={erro} />;
  if (!d) return <Carregando />;
  return (
    <div className="detalhe">
      <div className="metricas">
        {PARAMS.map(([k, rot]) => (
          <div className="metrica" key={k}>
            <span className="metrica-rotulo">{rot}</span>
            <span className="metrica-valor">{d[k] == null ? "—" : fmt(Number(d[k]))}</span>
          </div>
        ))}
        <div className="metrica">
          <span className="metrica-rotulo">Origem do ka</span>
          <span className="metrica-valor">{d.ka_metodo || "—"}</span>
        </div>
      </div>
      {d.parametros_faltantes && d.parametros_faltantes.length > 0 && (
        <Aviso tipo="aviso">Parâmetros faltantes: {d.parametros_faltantes.join(", ")}</Aviso>
      )}
      <h4>Fontes dos parâmetros</h4>
      {d.fontes && d.fontes.length > 0 ? (
        <div className="tabela-rolagem">
          <table className="tabela tabela-fontes">
            <thead>
              <tr><th>Parâmetro</th><th>Valor</th><th>Unidade</th><th>População</th><th>Fonte</th><th>Método</th></tr>
            </thead>
            <tbody>
              {d.fontes.map((f, i) => (
                <tr key={i}>
                  <td>{f.parametro}</td>
                  <td>{f.valor == null ? "—" : fmt(Number(f.valor))}</td>
                  <td>{f.unidade}</td>
                  <td>{f.populacao}</td>
                  <td className="quebra">{f.fonte_doi}</td>
                  <td>{f.metodo}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <p className="nota">Nenhuma fonte registrada.</p>
      )}
    </div>
  );
}

function Importacao({ onConcluido }) {
  const [resultado, setResultado] = useState(null);
  const [erro, setErro] = useState(null);
  const [lendo, setLendo] = useState(false);

  async function aoEscolher(e) {
    const arq = e.target.files?.[0];
    e.target.value = "";
    if (!arq) return;
    setErro(null);
    setResultado(null);
    setLendo(true);
    try {
      const texto = await arq.text();
      const ehCsv = arq.name.toLowerCase().endsWith(".csv");
      const r = await importarFarmacos(texto, ehCsv);
      setResultado(r);
      onConcluido();
    } catch (err) {
      setErro(err);
    } finally {
      setLendo(false);
    }
  }

  return (
    <Card titulo="Importar e exportar catálogo">
      <div className="acoes acoes-linha">
        <label className="btn btn-sec arquivo">
          {lendo ? "Importando…" : "Importar CSV ou JSON"}
          <input type="file" accept=".csv,.json,text/csv,application/json" onChange={aoEscolher} hidden />
        </label>
        <a className="btn btn-sec" href={urlExportacao("csv")}>Exportar CSV</a>
        <a className="btn btn-sec" href={urlExportacao("json")}>Exportar JSON</a>
      </div>
      <p className="nota">
        Dica: exporte o catálogo primeiro para ver o formato esperado. Nomes repetidos (ignorando acento e maiúsculas) são
        contados como duplicados e não sobrescrevem o que já existe.
      </p>
      <ErrorBox error={erro} onClose={() => setErro(null)} />
      {resultado && (
        <div className="import-res">
          <div className="metricas">
            <div className="metrica"><span className="metrica-rotulo">Recebidos</span><span className="metrica-valor">{resultado.recebidos}</span></div>
            <div className="metrica"><span className="metrica-rotulo">Criados</span><span className="metrica-valor ok">{resultado.criados}</span></div>
            <div className="metrica"><span className="metrica-rotulo">Duplicados</span><span className="metrica-valor">{resultado.duplicados}</span></div>
            <div className="metrica"><span className="metrica-rotulo">Inválidos</span><span className="metrica-valor ruim">{resultado.invalidos}</span></div>
          </div>
          {resultado.itens && resultado.itens.length > 0 && (
            <div className="tabela-rolagem">
              <table className="tabela">
                <thead><tr><th>Nome</th><th>Resultado</th><th>Detalhes</th></tr></thead>
                <tbody>
                  {resultado.itens.map((it, i) => (
                    <tr key={i}>
                      <td>{it.nome}</td>
                      <td>{it.resultado}</td>
                      <td>{(it.detalhes || []).join("; ")}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </Card>
  );
}

export default function FarmacosPage() {
  const [q, setQ] = useState("");
  const [soCompletos, setSoCompletos] = useState(false);
  const [lista, setLista] = useState(null);
  const [erro, setErro] = useState(null);
  const [aberto, setAberto] = useState(null);
  const [form, setForm] = useState(undefined); // undefined = oculto, null = novo, objeto = editar
  const [msg, setMsg] = useState(null);

  const carregar = useCallback(() => {
    listarFarmacos({ q, completo: soCompletos ? true : undefined })
      .then((l) => { setLista(l); setErro(null); })
      .catch((e) => { setErro(e); setLista([]); });
  }, [q, soCompletos]);

  useEffect(() => {
    const t = setTimeout(carregar, 250); // espera o usuário parar de digitar
    return () => clearTimeout(t);
  }, [carregar]);

  async function editar(id) {
    try {
      setForm(await obterFarmaco(id));
    } catch (e) { setErro(e); }
  }

  async function excluir(d) {
    if (!window.confirm(`Excluir “${d.nome}”? Essa ação não pode ser desfeita.`)) return;
    try {
      await removerFarmaco(d.id);
      setMsg(`“${d.nome}” excluído.`);
      if (aberto === d.id) setAberto(null);
      carregar();
    } catch (e) { setErro(e); }
  }

  return (
    <div>
      <div className="intro">
        <h2>Catálogo de fármacos</h2>
        <p>Parâmetros farmacocinéticos usados no cálculo. Cada valor tem fonte e população registradas.</p>
      </div>

      <ErrorBox error={erro} onClose={() => setErro(null)} />
      {msg && <Aviso tipo="ok">{msg}</Aviso>}

      {form !== undefined ? (
        <FarmacoForm
          farmaco={form}
          onCancelar={() => setForm(undefined)}
          onSalvo={(d) => { setForm(undefined); setMsg(`“${d.nome}” salvo.`); carregar(); }}
        />
      ) : (
        <>
          <div className="barra">
            <input
              type="search"
              placeholder="Buscar fármaco pelo nome…"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              aria-label="Buscar fármaco"
            />
            <label className="check">
              <input type="checkbox" checked={soCompletos} onChange={(e) => setSoCompletos(e.target.checked)} />
              só completos
            </label>
            <button className="btn" onClick={() => { setMsg(null); setForm(null); }}>Novo fármaco</button>
          </div>

          {lista === null ? (
            <Carregando />
          ) : lista.length === 0 ? (
            <p className="vazio">Nenhum fármaco encontrado.</p>
          ) : (
            <div className="tabela-rolagem">
              <table className="tabela">
                <thead>
                  <tr><th>Nome</th><th>Via</th><th>Situação</th><th>Origem</th><th></th></tr>
                </thead>
                <tbody>
                  {lista.map((d) => (
                    <React.Fragment key={d.id}>
                      <tr>
                        <td><strong>{d.nome}</strong></td>
                        <td>{d.via}</td>
                        <td>
                          {d.completo ? (
                            <span className="selo selo-ok">completo</span>
                          ) : (
                            <span className="selo selo-aviso" title={(d.parametros_faltantes || []).join(", ")}>
                              faltam {(d.parametros_faltantes || []).length}
                            </span>
                          )}
                        </td>
                        <td>{d.origem}</td>
                        <td className="acoes-tabela">
                          <button className="btn-link" onClick={() => setAberto(aberto === d.id ? null : d.id)}>
                            {aberto === d.id ? "ocultar" : "detalhes"}
                          </button>
                          <button className="btn-link" onClick={() => { setMsg(null); editar(d.id); }}>editar</button>
                          <button className="btn-link perigo" onClick={() => excluir(d)}>excluir</button>
                        </td>
                      </tr>
                      {aberto === d.id && (
                        <tr className="linha-detalhe"><td colSpan={5}><Detalhe id={d.id} /></td></tr>
                      )}
                    </React.Fragment>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          <Importacao onConcluido={carregar} />
        </>
      )}
    </div>
  );
}
