import React, { useState } from "react";
import CalculoPage from "./components/CalculoPage.jsx";
import FarmacosPage from "./components/FarmacosPage.jsx";
import HistoricoPage from "./components/HistoricoPage.jsx";
import { API_URL } from "./api.js";

const ABAS = [
  { id: "calcular", rotulo: "Calcular", Pagina: CalculoPage },
  { id: "farmacos", rotulo: "Fármacos", Pagina: FarmacosPage },
  { id: "historico", rotulo: "Histórico", Pagina: HistoricoPage },
];

export default function App() {
  const [aba, setAba] = useState(() => {
    const h = window.location.hash.replace("#", "");
    return ABAS.some((a) => a.id === h) ? h : "calcular";
  });

  function ir(id) {
    setAba(id);
    window.location.hash = id;
  }

  const Outra = ABAS.find((a) => a.id === aba).Pagina;

  return (
    <div className="app">
      <header className="topo">
        <div className="topo-in">
          <div>
            <h1>PKDose</h1>
            <p>Intervalo ótimo entre doses · modelo de 1 compartimento com absorção oral</p>
          </div>
          <nav aria-label="Seções">
            {ABAS.map((a) => (
              <button key={a.id} className={a.id === aba ? "ativa" : ""} onClick={() => ir(a.id)}>
                {a.rotulo}
              </button>
            ))}
          </nav>
        </div>
      </header>
      <main className="conteudo">
        {/* A tela de cálculo fica montada (só escondida) para não perder o resultado ao trocar de aba. */}
        <div hidden={aba !== "calcular"}><CalculoPage /></div>
        {/* As demais remontam a cada visita, para sempre mostrar dados atuais. */}
        {aba !== "calcular" && <Outra key={aba} />}
      </main>
      <footer className="rodape">
        Projeto acadêmico — Resolução Diferencial de Problemas · API: {API_URL}
        <br />
        Valores ilustrativos; não substituem avaliação clínica.
      </footer>
    </div>
  );
}
