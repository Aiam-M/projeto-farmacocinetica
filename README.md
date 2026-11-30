# Recomendação de intervalo entre doses (τ) — Cálculo 1, Projeto 2º bimestre

Dado um fármaco, os dados do paciente (peso, idade, sexo, creatinina) e a dose, o sistema calcula a curva de
concentração (Bateman), o pico (Tmax, Cmax) e recomenda o **maior intervalo τ** que mantém
`Cmin,ss ≥ C_eficaz` e `Cmax,ss ≤ C_tóxica`.

```
React (outra pessoa) -> Spring Boot (REST, validação, PostgreSQL) -> FastAPI + SymPy (pk-service)
```

| Pasta         | O que é                                                                   | Status |
|---------------|---------------------------------------------------------------------------|--------|
| `backend/`    | Spring Boot 3.5 / Java 21: API, validação, persistência, logs             | pronto |
| `pk-service/` | FastAPI + SymPy: modelo, otimização de τ, sensibilidade                   | pronto |
| `frontend/`   | React                                                                     | a cargo de outra pessoa |
| `docker-compose.yml` | postgres + pk-service + backend                                    | pronto |

## Executar
```bash
docker compose up --build        # API em http://localhost:8080 ; pk-service em :8000 ; postgres em :5432
```
Desenvolvimento sem Docker:
```bash
cd pk-service && python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
.venv/bin/python -m pytest                      # 47 testes
.venv/bin/uvicorn api:app --port 8000
cd backend && ./mvnw test                       # 19 testes (sem banco)
./mvnw spring-boot:run                          # requer PostgreSQL (veja DB_URL/DB_USER/DB_PASSWORD)
```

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

## Banco
Esquema do documento (`V1__schema.sql`, Flyway) + coluna `nome_normalizado UNIQUE` (minúsculas, sem acentos) para
impedir fármacos duplicados.

## Matemática (resumo — detalhes em `pk-service/pk_model.py`)
`C(t)=K(e^{-ke t}-e^{-ka t})`, `Tmax=ln(ka/ke)/(ka-ke)` (de `dC/dt=0`), `C''(Tmax)<0`;
superposição em forma fechada e estado estacionário; `Cmin,ss(τ)` e `Cmax,ss(τ)` decrescentes em τ →
o ótimo está na **borda** da restrição `Cmin,ss(τ)=C_eficaz` (bisseção), não em ponto crítico interior.

