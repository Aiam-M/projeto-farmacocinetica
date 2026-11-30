import React, { useEffect, useState } from "react";
import { listarCalculos, listarFarmacos, obterCalculo, obterFarmaco } from "../api.js";
import { Carregando, ErrorBox } from "./ui.jsx";
import ResultadoView from "./ResultadoView.jsx";
import { fmt, fmtData } from "../format.js";

const TAMANHO = 15;

export default function HistoricoPage() {
  const [farmacos, setFarmacos] = useState([]);
  const [drugId, setDrugId] = useState("");
  const [pagina, setPagina] = useState(0);
  const [lista, setLista] = useState(null);
  const [erro, setErro] = useState(null);
  const [detalhe, setDetalhe] = useState(null); // { resultado, farmaco }
  const [abrindo, setAbrindo] = useState(null);

  useEffect(() => {
    listarFarmacos().then(setFarmacos).catch(() => {});
  }, []);

  useEffect(() => {
    setLista(null);
    listarCalculos({ drugId: drugId || undefined, page: pagina, size: TAMANHO })
      .then((l) => { setLista(l); setErro(null); })
      .catch((e) => { setErro(e); setLista([]); });
  }, [drugId, pagina]);

  async function abrir(id) {
    setAbrindo(id);
    setErro(null);
    try {
      const resultado = await obterCalculo(id);
      const farmaco = await obterFarmaco(resultado.drug_id).catch(() => null);
      setDetalhe({ resultado, farmaco });
    } catch (e) {
      setErro(e);
    } finally {
      setAbrindo(null);
    }
  }

  if (detalhe) {
    return (
      <div>
        <button className="btn btn-sec" onClick={() => setDetalhe(null)}>← Voltar ao histórico</button>
        <ResultadoView resultado={detalhe.resultado} farmaco={detalhe.farmaco} entrada={detalhe.resultado.entrada} />
        <p className="nota">Os limiares do gráfico vêm do cadastro atual do fármaco; se ele foi editado depois do cálculo, podem diferir.</p>
      </div>
    );
  }

  return (
    <div>
      <div className="intro">
        <h2>Histórico de cálculos</h2>
        <p>Todo cálculo é salvo com a entrada, a saída e a versão do modelo, para poder ser conferido depois.</p>
      </div>
      <ErrorBox error={erro} onClose={() => setErro(null)} />

      <div className="barra">
        <label htmlFor="h-drug">Fármaco:</label>
        <select id="h-drug" value={drugId} onChange={(e) => { setPagina(0); setDrugId(e.target.value); }}>
          <option value="">Todos</option>
          {farmacos.map((d) => <option key={d.id} value={d.id}>{d.nome}</option>)}
        </select>
      </div>

      {lista === null ? (
        <Carregando />
      ) : lista.length === 0 ? (
        <p className="vazio">{pagina > 0 ? "Sem mais resultados." : "Nenhum cálculo registrado ainda."}</p>
      ) : (
        <div className="tabela-rolagem">
          <table className="tabela">
            <thead>
              <tr><th>#</th><th>Data</th><th>Fármaco</th><th>Paciente</th><th>Modo</th><th>τ recomendado</th><th>Viável</th><th></th></tr>
            </thead>
            <tbody>
              {lista.map((c) => {
                const e = c.entrada || {};
                return (
                  <tr key={c.id}>
                    <td>{c.id}</td>
                    <td>{fmtData(c.criado_em)}</td>
                    <td>{c.drug_nome}</td>
                    <td>{fmt(e.dose_mg)} mg · {fmt(e.peso_kg)} kg · {fmt(e.idade)} a · {e.sexo}</td>
                    <td>{e.modo === "unica" ? "dose única" : "múltiplas"}</td>
                    <td>{c.tau_recomendado == null ? "—" : `${fmt(c.tau_recomendado)} h`}</td>
                    <td>
                      {c.viavel == null ? "—" : c.viavel ? <span className="selo selo-ok">sim</span> : <span className="selo selo-ruim">não</span>}
                    </td>
                    <td><button className="btn-link" disabled={abrindo === c.id} onClick={() => abrir(c.id)}>{abrindo === c.id ? "abrindo…" : "abrir"}</button></td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <div className="paginacao">
        <button className="btn btn-sec" disabled={pagina === 0} onClick={() => setPagina((p) => p - 1)}>← Anterior</button>
        <span>Página {pagina + 1}</span>
        <button className="btn btn-sec" disabled={!lista || lista.length < TAMANHO} onClick={() => setPagina((p) => p + 1)}>Próxima →</button>
      </div>
    </div>
  );
}
