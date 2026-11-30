-- Esquema conforme o documento do projeto, com UMA adição: nome_normalizado
-- (minúsculas, sem acentos, espaços colapsados) com UNIQUE, para impedir fármacos duplicados
-- ("Paracetamol", "paracetamol " e "Paracetamól" são o mesmo fármaco).
CREATE TABLE drug (
  id              SERIAL PRIMARY KEY,
  nome            TEXT NOT NULL UNIQUE,
  nome_normalizado TEXT NOT NULL UNIQUE,
  via             TEXT NOT NULL DEFAULT 'oral',
  f               NUMERIC,                 -- biodisponibilidade, 0 < F <= 1
  v_ref           NUMERIC,                 -- L, para peso_ref
  peso_ref        NUMERIC DEFAULT 70,      -- kg
  cl_ref          NUMERIC,                 -- L/h
  fe              NUMERIC,                 -- fração de eliminação renal, 0..1
  tfg_ref         NUMERIC,                 -- mL/min (população do estudo)
  ka              NUMERIC,                 -- 1/h
  ka_metodo       TEXT,                    -- 'publicado' | 'estimado'
  c_eficaz        NUMERIC,                 -- mg/L
  c_toxica        NUMERIC,                 -- mg/L
  completo        BOOLEAN NOT NULL DEFAULT FALSE,   -- só 'true' pode ser calculado
  origem          TEXT                     -- 'manual' | 'pkdb' | 'csv'
);

CREATE TABLE drug_param_source (
  id         SERIAL PRIMARY KEY,
  drug_id    INT REFERENCES drug(id) ON DELETE CASCADE,
  parametro  TEXT NOT NULL,
  valor      NUMERIC,
  unidade    TEXT,
  populacao  TEXT,
  fonte_doi  TEXT,
  metodo     TEXT
);
CREATE INDEX idx_param_source_drug ON drug_param_source(drug_id);

CREATE TABLE calculo (
  id            SERIAL PRIMARY KEY,
  drug_id       INT REFERENCES drug(id),
  criado_em     TIMESTAMPTZ DEFAULT now(),
  entrada       JSONB NOT NULL,
  saida         JSONB NOT NULL,
  versao_modelo TEXT NOT NULL
);
CREATE INDEX idx_calculo_drug ON calculo(drug_id);
CREATE INDEX idx_calculo_criado ON calculo(criado_em DESC);
