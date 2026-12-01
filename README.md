# PKDose — recomendação do intervalo entre doses (τ) · Cálculo 1, Projeto do 2º bimestre

Dado um fármaco, os dados do paciente (peso, idade, sexo, creatinina) e a dose, o sistema calcula a curva de
concentração (função de Bateman), o pico (Tmax, Cmax) e recomenda o **maior intervalo τ** que mantém
`Cmin,ss ≥ C_eficaz` e `Cmax,ss ≤ C_tóxica`. A tela mostra a recomendação, a justificativa matemática
(“Como a solução foi escolhida”), a sensibilidade aos parâmetros e avisa quando a dose é tóxica ou quando não existe τ seguro.

> Trabalho acadêmico. Os parâmetros dos fármacos são ilustrativos e **não servem para decisões clínicas**.

```
React + Vite (frontend) -> Spring Boot (REST, validação, PostgreSQL) -> FastAPI + SymPy (pk-service)
```

| Pasta         | O que é                                                                   |
|---------------|---------------------------------------------------------------------------|
| `frontend/`   | React 18 + Vite: formulário, gráfico, justificativa, catálogo, histórico  |
| `backend/`    | Spring Boot 3.5 / Java 21: API, validação, persistência, logs             |
| `pk-service/` | FastAPI + SymPy: modelo, otimização de τ, sensibilidade                   |
| `docker-compose.yml` | postgres + pk-service + backend                                    |

## Requisitos
- **Docker** e **Docker Compose** (caminho recomendado: sobe banco, cálculo e API).
- **Node.js 20 ou mais novo** e npm, para o frontend.
- Só para rodar sem Docker: Java 21, Python 3.12 e PostgreSQL 16.

## Instalação e execução

### 1. Backend (API + cálculo + banco)
```bash
docker compose up --build        # API em http://localhost:8080 ; pk-service em :8000 ; postgres em :5432
```
Na primeira vez o Docker baixa as imagens e o Maven baixa as dependências, então demora alguns minutos.
Para conferir: abra `http://localhost:8080/api/drugs`; deve aparecer a lista de fármacos em JSON.

### 2. Frontend
```bash
cd frontend
npm install
npm run dev                      # http://localhost:5173
```
O backend libera CORS para `localhost:5173` e `localhost:3000`. Para apontar para outra API, copie
`frontend/.env.example` para `frontend/.env` e altere `VITE_API_URL`. Build de produção: `npm run build`.

### Desenvolvimento sem Docker
```bash
cd pk-service && python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
.venv/bin/python -m pytest                      # 47 testes
.venv/bin/uvicorn api:app --port 8000
cd backend && ./mvnw test                       # 19 testes (sem banco)
./mvnw spring-boot:run                          # requer PostgreSQL (veja DB_URL/DB_USER/DB_PASSWORD)
```
No Windows, ative o ambiente com `.venv\Scripts\activate` e use `mvnw.cmd`.

## Exemplos de uso

### Pela interface
Na aba **Calcular**, escolha **Levetiracetam**, clique no paciente de exemplo **“Idosa, função renal reduzida”**
(500 mg, 58 kg, 78 anos, sexo F, creatinina 1,6 mg/dL), modo “Múltiplas doses”, e clique em **Calcular**.

Resultado esperado: TFG ≈ 26,5 mL/min, meia-vida ≈ 11,5 h, **τ recomendado ≈ 11,95 h** (horário prático de 8 h),
com o vale no estado estacionário exatamente em 12 mg/L (a concentração eficaz). Para o “Adulto saudável”
(500 mg, 70 kg, 35 anos, creatinina 0,9) o τ recomendado é ≈ 6,00 h. Uma dose alta demais mostra o aviso vermelho
de dose tóxica, ou a mensagem de que nenhum τ é seguro quando a janela é vazia.

### Pela API
```bash
curl -X POST http://localhost:8080/api/calculos -H "Content-Type: application/json" \
  -d '{"drug_id":3,"dose_mg":500,"peso_kg":58,"idade":78,"sexo":"F","creatinina_mg_dl":1.6,"modo":"multipla","n_doses":null,"tau_h":null}'
```
(`drug_id` 3 é o levetiracetam no cadastro inicial; confira em `GET /api/drugs`.)

## Importar e exportar os dados (fármacos)
**Pela interface:** aba **Fármacos** → “Exportar CSV” / “Exportar JSON” baixa o catálogo; “Importar CSV ou JSON” envia um
arquivo e mostra quantos itens foram criados, duplicados ou inválidos, com o motivo de cada um.

**Pela API:**
```bash
curl -o farmacos.csv  "http://localhost:8080/api/drugs/export?formato=csv"
curl -o farmacos.json "http://localhost:8080/api/drugs/export?formato=json"
curl -X POST http://localhost:8080/api/drugs/import -H "Content-Type: text/csv"        --data-binary @farmacos.csv
curl -X POST http://localhost:8080/api/drugs/import -H "Content-Type: application/json" --data-binary @farmacos.json
```
Formato do CSV (primeira linha obrigatória, só `nome` é obrigatória):
`nome,via,f,v_ref,peso_ref,cl_ref,fe,tfg_ref,ka,ka_metodo,c_eficaz,c_toxica,origem,fonte_doi,populacao`.
Números aceitam ponto ou vírgula decimal. Nomes repetidos (ignorando maiúsculas e acentos) são contados como
**duplicados** e não sobrescrevem o cadastro existente; fármacos com parâmetros faltando entram como “incompleto”
e só podem ser usados em cálculos depois de completados (edição na aba Fármacos).

## Reproduzir os experimentos com SymPy
Todas as expressões (derivadas, estado estacionário, sensibilidade) são construídas com SymPy no início de
`pk-service/pk_model.py` e convertidas em funções numéricas com `lambdify`.
```bash
cd pk-service
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
.venv/bin/python -m pytest -q          # 47 testes: conferem as fórmulas contra soluções numéricas
```
Para reproduzir a derivação e o exemplo do relatório (levetiracetam 500 mg, adulto saudável), salve como
`pk-service/reproduzir.py` e rode `python reproduzir.py`:
```python
import pk_model as pk

# 1) Derivação simbólica (SymPy)
print("Tmax            =", pk.TMAX_EXPR)                                   # de dC/dt = 0
print("C''(Tmax)       =", pk.sp.simplify(pk.D2C_AT_TMAX))                 # < 0  =>  máximo
print("dCmin,ss/dtau   =", pk.sp.simplify(pk.sp.diff(pk.CMIN_SS_EXPR, pk.tau)))  # < 0  =>  ótimo na borda

# 2) Otimização numérica para um paciente (TFG por Cockcroft-Gault)
tfg = (140 - 35) * 70 / (72 * 0.9)                       # 35 anos, 70 kg, creatinina 0,9
cl = (1 - 0.66) * 4.7 + 0.66 * 4.7 * tfg / 100           # CL = (1-fe)·CLref + fe·CLref·TFG/TFGref
p = pk.PKParams(ka=3.754, ke=cl / 48.5, V=48.5, F=1.0, D=500)
r = pk.analyze(p, c_ef=12, c_tox=46, modo="multipla")
print(r["regime"]["tau_recomendado"], r["regime"]["cmin_ss"], r["regime"]["cmax_ss"])
```
Valores esperados: τ* ≈ 6,00 h, Cmin,ss = 12,0 mg/L e Cmax,ss ≈ 20,3 mg/L.

## API (Spring — o front só fala com esta)
| Método | Rota | Função |
|---|---|---|
| GET | `/api/drugs?q=&completo=` | lista (busca por nome sem acento/caixa; filtro completo) |
| GET | `/api/drugs/{id}` | parâmetros, fontes e `parametros_faltantes` |
| POST | `/api/drugs` | **cadastro manual** (nome obrigatório; nome repetido → 409 com `extra.drug_id_existente`) |
| PUT | `/api/drugs/{id}` | completa/corrige parâmetros e fontes (recalcula `completo`) |
| DELETE | `/api/drugs/{id}` | remove (409 se há cálculos no histórico) |
| POST | `/api/calculos` | valida, calcula, **salva** e devolve |
| GET | `/api/calculos?drug_id=&page=&size=` · `/api/calculos/{id}` | histórico |
| POST | `/api/drugs/import` | corpo bruto `text/csv` ou `application/json` |
| GET | `/api/drugs/export?formato=csv\|json` | exporta o catálogo |

Códigos: **422** entrada fora de faixa/inválida · **409** fármaco incompleto (lista os parâmetros faltantes) ou nome
duplicado · **404** · **503/502** pk-service indisponível/contrato quebrado. Janela inviável **não** é erro:
`200` com `regime.viavel=false`, `regime.motivos` e sem `tau_recomendado`.

Exemplo de entrada de `POST /api/calculos`:
```json
{"drug_id":1,"dose_mg":25,"peso_kg":70,"idade":55,"sexo":"M","creatinina_mg_dl":1.1,
 "modo":"multipla","n_doses":null,"tau_h":null}
```
`modo`: `unica` | `multipla`; `n_doses=null` → estado estacionário; `tau_h=null` → recomenda.

## Regras de negócio configuráveis (`backend/src/main/resources/application.yml`, prefixo `pk`)
- Faixas plausíveis: peso 2–300 kg, idade 0–120 anos, creatinina 0,2–15 mg/dL (fora → 422).
- τ ∈ [1, 48] h; TFG < 30 mL/min → τ_max = 24 h + aviso.
- Fármaco só é calculável com `completo = true` (calculado automaticamente: todos os parâmetros presentes).

## Banco de dados
PostgreSQL, esquema versionado com Flyway (`backend/src/main/resources/db/migration`: `V1__schema.sql` cria as
tabelas, `V2__seed.sql` carrega cinco fármacos de exemplo).

| Tabela | Conteúdo |
|---|---|
| `drug` | fármaco e seus parâmetros (`f`, `v_ref`, `peso_ref`, `cl_ref`, `fe`, `tfg_ref`, `ka`, `c_eficaz`, `c_toxica`), `completo` e `nome_normalizado` (único: minúsculas, sem acentos, impede duplicados) |
| `drug_param_source` | fonte de **cada parâmetro**: valor, unidade, população, DOI/referência e método |
| `calculo` | histórico: `entrada` (JSON), `saida` (JSON), data e versão do modelo |

## Estrutura de arquivos
```
.
├── docker-compose.yml
├── frontend/                React + Vite (src/components: Calculo, Resultado, Gráfico, Fármacos, Histórico)
├── backend/                 Spring Boot (web, service, domain, repo, pk) + Flyway
└── pk-service/              FastAPI + SymPy (pk_model.py, api.py, tests/)
```

## Matemática (resumo — detalhes em `pk-service/pk_model.py` e no relatório)
`C(t)=K(e^{-ke t}-e^{-ka t})`, `Tmax=ln(ka/ke)/(ka-ke)` (de `dC/dt=0`), `C''(Tmax)<0`;
superposição em forma fechada e estado estacionário; `Cmin,ss(τ)` e `Cmax,ss(τ)` decrescentes em τ →
o ótimo está na **borda** da restrição `Cmin,ss(τ)=C_eficaz` (bisseção), não em ponto crítico interior.

## Autores e licença
Aiam Maia e Arthur Ono — Cálculo 1 (CESUPA), dezembro de 2026. Distribuído sob a licença **MIT** (arquivo `LICENSE`).
