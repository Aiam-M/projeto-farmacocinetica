-- Seed de fármacos de exemplo para o projeto acadêmico.
-- Valores ilustrativos: todos os parâmetros estão marcados como 'estimado' e NÃO devem ser usados clinicamente.
-- ON CONFLICT: se um fármaco com o mesmo nome normalizado já existir, ele é mantido e o seed é ignorado.

INSERT INTO drug (nome, nome_normalizado, via, f, v_ref, peso_ref, cl_ref, fe, tfg_ref,
                  ka, ka_metodo, c_eficaz, c_toxica, completo, origem)
VALUES
  ('Digoxina', 'digoxina', 'oral', 0.70, 400, 70, 6.0, 0.70, 100, 2.591, 'estimado', 0.0005, 0.002, TRUE, 'csv'),
  ('Lítio', 'litio', 'oral', 0.95, 56, 70, 1.5, 0.95, 100, 3.220, 'estimado', 4.16, 8.33, TRUE, 'csv'),
  ('Levetiracetam', 'levetiracetam', 'oral', 1.00, 48.5, 70, 4.7, 0.66, 100, 3.754, 'estimado', 12, 46, TRUE, 'csv'),
  ('Gabapentina', 'gabapentina', 'oral', 0.60, 58, 70, 6.84, 1.00, 114, 0.954, 'estimado', 2, 20, TRUE, 'csv'),
  ('Metformina', 'metformina', 'oral', 0.55, 360, 70, 37.62, 0.90, 120, 1.013, 'estimado', 0.5, 2.5, TRUE, 'csv')
ON CONFLICT (nome_normalizado) DO NOTHING;

-- Fontes por parâmetro. Só são inseridas para fármacos criados por este seed
-- (evita duplicar fontes de um fármaco que já existia antes da migração).
INSERT INTO drug_param_source (drug_id, parametro, valor, unidade, populacao, fonte_doi, metodo)
SELECT d.id, s.parametro, s.valor, s.unidade, s.populacao, s.fonte, 'estimado'
FROM (VALUES
  ('digoxina', 'f', 0.70, 'fração', 'adultos', 'Bula DailyMed (60-80%); UNIL Sepia 70% https://sepia2.unil.ch/pharmacology/drugs/digoxin/'),
  ('digoxina', 'v_ref', 400, 'L', 'adultos 70 kg', 'UNIL Sepia; literatura: Vss 6,3-7,3 L/kg (PMC4984589; uspharmacist.com/article/digoxin-toxicity-a-review)'),
  ('digoxina', 'cl_ref', 6.0, 'L/h', 'adultos', 'UNIL Sepia https://sepia2.unil.ch/pharmacology/drugs/digoxin/'),
  ('digoxina', 'fe', 0.70, 'fração', 'adultos', 'Busca confirma eliminação renal predominante (PMID 322907) mas sem percentual; 0.70 é valor de referência geral'),
  ('digoxina', 'tfg_ref', 100, 'mL/min', 'adulto saudável', 'Padrão assumido'),
  ('digoxina', 'tmax_obs', 2.0, 'h', 'adultos', 'Bula DailyMed: pico sérico em 1 a 3 h (ponto médio usado para estimar ka)'),
  ('digoxina', 'ka', 2.591, '1/h', 'adultos', 'Estimado por Tmax=2.0 h e ke=CL/V'),
  ('digoxina', 'c_eficaz', 0.0005, 'mg/L', 'IC e arritmias', '0.5 ng/mL; PMC3646412 (faixas 0.5-2.0 ng/mL); IC: 0.5-0.9 ng/mL (US Pharmacist)'),
  ('digoxina', 'c_toxica', 0.002, 'mg/L', 'IC e arritmias', '2.0 ng/mL, limite superior da faixa (PMC3646412). Para IC usar 0.0009 (0.9 ng/mL)'),

  ('litio', 'f', 0.95, 'fração', 'adultos (liberação imediata)', 'PMC4422246 doi:10.2215/CJN.10021014 (95-100%)'),
  ('litio', 'v_ref', 56, 'L', 'adultos 70 kg', '0.8 L/kg x 70; faixa 0.7-0.9 L/kg (PMC4422246)'),
  ('litio', 'cl_ref', 1.5, 'L/h', 'adultos', '25 mL/min; faixa publicada 10-40 mL/min (JCI, m.jci.org/references/scholar/30814/B75)'),
  ('litio', 'fe', 0.95, 'fração', 'adultos', 'Excreção >95% renal (Wikipedia; KDP DrugBook: renal)'),
  ('litio', 'tfg_ref', 100, 'mL/min', 'adulto saudável', 'Padrão assumido'),
  ('litio', 'tmax_obs', 1.5, 'h', 'adultos (IR)', '1.0-2.0 h para liberação imediata (JCI)'),
  ('litio', 'ka', 3.220, '1/h', 'adultos', 'Estimado por Tmax=1.5 h e ke=CL/V'),
  ('litio', 'c_eficaz', 4.16, 'mg/L', 'Li elementar', '0.6 mmol/L x 6.94 mg/mmol (PMC4422246: 0.6-1.2 mEq/L)'),
  ('litio', 'c_toxica', 8.33, 'mg/L', 'Li elementar', '1.2 mmol/L x 6.94; limite superior da faixa. Toxicidade clínica geralmente >1.5 mmol/L (10.4 mg/L)'),
  ('litio', 'nota_dose', 56.4, 'mg Li', 'por 300 mg de Li2CO3', '300 x (2x6.94/73.89) = 56.4 mg de Li elementar. O modelo usa Li elementar'),

  ('levetiracetam', 'f', 1.00, 'fração', 'adultos', 'Patsalos 2004 doi:10.2165/00003088-200443110-00002 (>95%); Leeds NHS (100%)'),
  ('levetiracetam', 'v_ref', 48.5, 'L', 'voluntários saudáveis (chineses)', 'Vz/F, PMC2000749 tabela 1; Patsalos: 0.5-0.7 L/kg'),
  ('levetiracetam', 'cl_ref', 4.7, 'L/h', 'voluntários saudáveis', 'CL/F, PMC2000749 (F~1, CL=CL/F)'),
  ('levetiracetam', 'fe', 0.66, 'fração', 'adultos', 'Bula Keppra: 66% da dose excretada inalterada na urina'),
  ('levetiracetam', 'tfg_ref', 100, 'mL/min', 'adulto saudável', 'Padrão assumido'),
  ('levetiracetam', 'tmax_obs', 1.0, 'h', 'adultos', 'Bula Keppra: pico em cerca de 1 h (estudo PMC2000749: mediana 0.5 h)'),
  ('levetiracetam', 'ka', 3.754, '1/h', 'adultos', 'Estimado por Tmax=1.0 h e ke=CL/V'),
  ('levetiracetam', 'c_eficaz', 12, 'mg/L', 'epilepsia (vale)', 'Faixa de referência de laboratório 12-46 mg/L (Leeds NHS; Newcastle NHS)'),
  ('levetiracetam', 'c_toxica', 46, 'mg/L', 'epilepsia', 'Limite superior da faixa de referência 12-46 mg/L'),

  ('gabapentina', 'f', 0.60, 'fração', 'adultos (dose baixa)', 'PubMed 20818832: 60% a 900 mg/dia, cai a 33% a 3600 mg/dia'),
  ('gabapentina', 'v_ref', 58, 'L', 'adultos', 'Bula (ndclist.com/ndc/76282-321/label): 58 ± 6 L após 150 mg IV'),
  ('gabapentina', 'cl_ref', 6.84, 'L/h', 'adultos função renal normal', 'CL/F ~190 mL/min (bula) x F 0.60 = 114 mL/min'),
  ('gabapentina', 'fe', 1.00, 'fração', 'adultos', 'Bula: eliminada por excreção renal inalterada, sem metabolismo apreciável'),
  ('gabapentina', 'tfg_ref', 114, 'mL/min', 'estudo de insuficiência renal da bula', 'Bula: grupo de maior CrCl (13 a 114 mL/min)'),
  ('gabapentina', 'tmax_obs', 2.5, 'h', 'adultos', 'Medlink: pico em 2 a 3 h após 300 mg'),
  ('gabapentina', 'ka', 0.954, '1/h', 'adultos', 'Estimado por Tmax=2.5 h e ke=CL/V'),
  ('gabapentina', 'c_eficaz', 2, 'mg/L', 'epilepsia (vale)', 'Faixa 2-20 mg/L (Mayo Clinic Labs; Leeds NHS)'),
  ('gabapentina', 'c_toxica', 20, 'mg/L', 'epilepsia', 'Limite superior da faixa; toxicidade >=25 mg/L (Mayo Clinic Labs)'),

  ('metformina', 'f', 0.55, 'fração', 'adultos', 'Graham 2011 doi:10.2165/11534750-000000000-00000 (55 ± 16%)'),
  ('metformina', 'v_ref', 360, 'L', 'adultos', 'V/F 654 L (bula Glucophage 850 mg) x F 0.55'),
  ('metformina', 'cl_ref', 37.62, 'L/h', 'adultos função renal normal', 'CL/F 1140 mL/min (Graham 2011) = 68.4 L/h x F 0.55'),
  ('metformina', 'fe', 0.90, 'fração', 'adultos', '~90% do absorvido eliminado por via renal em 24 h (protocolo clinicaltrials.gov NCT03583385/NCT01797523)'),
  ('metformina', 'tfg_ref', 120, 'mL/min', 'adultos', 'CLR = 4.3 x CLcr (Graham 2011); 510/4.3 = ~119'),
  ('metformina', 'tmax_obs', 2.5, 'h', 'adultos', 'Valor de referência geral; bula só confirma que alimento atrasa Tmax em 35 min'),
  ('metformina', 'ka', 1.013, '1/h', 'adultos', 'Estimado por Tmax=2.5 h e ke=CL/V'),
  ('metformina', 'c_eficaz', 0.5, 'mg/L', 'adultos', 'Sem faixa terapêutica estabelecida; valor assumido'),
  ('metformina', 'c_toxica', 2.5, 'mg/L', 'adultos', 'Graham 2011 sugere concentração MÉDIA no intervalo < 2.5 mg/L para evitar acidose láctica')
) AS s(nome_normalizado, parametro, valor, unidade, populacao, fonte)
JOIN drug d ON d.nome_normalizado = s.nome_normalizado
WHERE NOT EXISTS (SELECT 1 FROM drug_param_source x WHERE x.drug_id = d.id);
