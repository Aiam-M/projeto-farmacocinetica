# PKDose — frontend (React + Vite)

Interface do projeto de otimização do intervalo entre doses. Consome a API Spring Boot
(`http://localhost:8080`), que por sua vez chama o `pk-service` (FastAPI + SymPy).

## Telas
- **Calcular** — fármaco, dose e dados do paciente (persona) com validação das faixas aceitas pela API;
  botões de paciente de exemplo; resultado com τ recomendado, picos e vales, gráfico (com as linhas de
  C eficaz e C tóxica), sensibilidade, hipóteses, avisos e a seção **“Como a solução foi escolhida”**
  (ponto ótimo, janela viável de τ, critério da 1ª e 2ª derivada e passo a passo do sistema).
- **Fármacos** — catálogo com busca, cadastro, edição, exclusão, fontes de cada parâmetro e
  **importação/exportação** em CSV ou JSON.
- **Histórico** — cálculos anteriores (filtro por fármaco, paginação) e reabertura de cada resultado.

## Como rodar
Pré-requisitos: Node 20+ e a API no ar (`docker compose up` na raiz do repositório).

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173
```

A API libera CORS para `localhost:5173` e `localhost:3000`. Para apontar para outro endereço, copie
`.env.example` para `.env` e altere `VITE_API_URL`.

Build de produção: `npm run build` (arquivos em `dist/`).

## Importar e exportar fármacos
Na aba **Fármacos**: “Exportar CSV/JSON” baixa o catálogo; “Importar CSV ou JSON” envia o arquivo para
`POST /api/drugs/import` (o tipo é escolhido pela extensão do arquivo). O resultado mostra quantos itens foram
criados, duplicados ou inválidos, com o motivo de cada um.

## Estrutura
```
src/
  api.js                 cliente HTTP e tratamento de erros (422, 409, 502/503, sem conexão)
  format.js              números em pt-BR e marcas dos eixos
  components/
    CalculoPage.jsx      formulário + resultado
    ResultadoView.jsx    banner, métricas, gráfico, “Como a solução foi escolhida”, sensibilidade
    PkChart.jsx          gráfico SVG sem bibliotecas (tooltip, linhas de limiar)
    FarmacosPage.jsx     catálogo, detalhes, importação/exportação
    FarmacoForm.jsx      cadastro/edição
    HistoricoPage.jsx    histórico
```
