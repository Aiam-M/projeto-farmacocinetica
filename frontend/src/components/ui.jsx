import React from "react";

/** Mostra um ApiError (ou Error) com mensagem e detalhes. */
export function ErrorBox({ error, onClose }) {
  if (!error) return null;
  const status = error.status;
  let dica = null;
  if (status === 502 || status === 503) {
    dica = "O serviço de cálculo (pk-service, porta 8000) parece indisponível. Verifique se ele está no ar.";
  } else if (status === 409) {
    dica = "Conflito: fármaco incompleto (faltam parâmetros) ou nome já cadastrado.";
  } else if (status === 422) {
    dica = "Algum valor está fora da faixa permitida. Corrija os campos abaixo e tente de novo.";
  }
  return (
    <div className="alert alert-erro" role="alert">
      <div className="alert-topo">
        <strong>{status ? `Erro ${status}: ` : ""}{error.message}</strong>
        {onClose && (
          <button className="btn-link" onClick={onClose} aria-label="Fechar aviso">fechar</button>
        )}
      </div>
      {dica && <p>{dica}</p>}
      {error.detalhes && error.detalhes.length > 0 && (
        <ul>
          {error.detalhes.map((d, i) => (
            <li key={i}>{d}</li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function Aviso({ tipo = "info", children }) {
  return <div className={`alert alert-${tipo}`}>{children}</div>;
}

export function Card({ titulo, children, className = "" }) {
  return (
    <section className={`card ${className}`}>
      {titulo && <h3>{titulo}</h3>}
      {children}
    </section>
  );
}

export function Metrica({ rotulo, valor, unidade, dica }) {
  return (
    <div className="metrica" title={dica}>
      <span className="metrica-rotulo">{rotulo}</span>
      <span className="metrica-valor">
        {valor}
        {unidade && <small> {unidade}</small>}
      </span>
    </div>
  );
}

export function Carregando({ texto = "Carregando…" }) {
  return <p className="carregando" role="status">{texto}</p>;
}
