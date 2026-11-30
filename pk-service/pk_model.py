"""Modelo farmacocinético: 1 compartimento, absorção oral de 1ª ordem (Bateman).

As expressões simbólicas (SymPy) são construídas UMA vez, na importação do módulo,
e convertidas em funções numéricas com ``lambdify``. Nenhum ``solve`` roda por requisição.

Unidades: D [mg], V [L], ka/ke [1/h], t/tau [h], C [mg/L].
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field

import numpy as np
import sympy as sp

MODEL_VERSION = "bateman-1cmt-oral-v1"

# |ka-ke| <= EPS_EQ * max(ka, ke)  ->  ramo separado ka == ke (a fórmula geral cancela)
EPS_EQ = 1e-6
PRACTICAL_GRID_H = (1, 2, 3, 4, 6, 8, 12, 24, 48)

# ----------------------------------------------------------------------------
# 1. Expressões simbólicas (uma vez)
# ----------------------------------------------------------------------------
ka, ke, V, F, D, t, tau, n = sp.symbols("ka ke V F D t tau n", positive=True)

K = F * D * ka / (V * (ka - ke))
C_single = K * (sp.exp(-ke * t) - sp.exp(-ka * t))
dC = sp.diff(C_single, t)
d2C = sp.diff(C_single, t, 2)

# dC/dt = 0  ->  ka*e^{-ka t} = ke*e^{-ke t}  ->  t = ln(ka/ke)/(ka-ke)
TMAX_EXPR = sp.log(ka / ke) / (ka - ke)
CMAX_EXPR = C_single.subs(t, TMAX_EXPR)
D2C_AT_TMAX = d2C.subs(t, TMAX_EXPR)

# n doses (superposição, t desde a última dose, 0 <= t <= tau)
C_n = K * (
    sp.exp(-ke * t) * (1 - sp.exp(-n * ke * tau)) / (1 - sp.exp(-ke * tau))
    - sp.exp(-ka * t) * (1 - sp.exp(-n * ka * tau)) / (1 - sp.exp(-ka * tau))
)
# estado estacionário
C_ss = K * (
    sp.exp(-ke * t) / (1 - sp.exp(-ke * tau)) - sp.exp(-ka * t) / (1 - sp.exp(-ka * tau))
)
TSTAR_SS = sp.log(ka * (1 - sp.exp(-ke * tau)) / (ke * (1 - sp.exp(-ka * tau)))) / (ka - ke)
CMIN_SS_EXPR = C_ss.subs(t, tau)
CMAX_SS_EXPR = C_ss.subs(t, TSTAR_SS)

_ARGS = (ka, ke, V, F, D)
_ARGS_T = (ka, ke, V, F, D, t)
_ARGS_TAU = (ka, ke, V, F, D, tau)

_f_c = sp.lambdify(_ARGS_T, C_single, "numpy")
_f_d2c_tmax = sp.lambdify(_ARGS, D2C_AT_TMAX, "numpy")
_f_tmax = sp.lambdify((ka, ke), TMAX_EXPR, "numpy")
_f_cmax = sp.lambdify(_ARGS, CMAX_EXPR, "numpy")
_f_cn = sp.lambdify((ka, ke, V, F, D, t, tau, n), C_n, "numpy")
_f_css = sp.lambdify((ka, ke, V, F, D, t, tau), C_ss, "numpy")
_f_tstar = sp.lambdify(_ARGS_TAU, TSTAR_SS, "numpy")
_f_cmin_ss = sp.lambdify(_ARGS_TAU, CMIN_SS_EXPR, "numpy")
_f_cmax_ss = sp.lambdify(_ARGS_TAU, CMAX_SS_EXPR, "numpy")

# Derivadas parciais (sensibilidade). Cmax,ss usa o teorema do envelope:
# dCmax/dp = dC_ss/dp avaliado em t*  (porque dC_ss/dt(t*) = 0).
_SENS = {}
for _name, _sym in (("ke", ke), ("ka", ka), ("V", V)):
    _SENS[_name] = {
        "cmax_ss": sp.lambdify((ka, ke, V, F, D, tau),
                               sp.diff(C_ss, _sym).subs(t, TSTAR_SS), "numpy"),
        "cmin_ss": sp.lambdify(_ARGS_TAU, sp.diff(CMIN_SS_EXPR, _sym), "numpy"),
    }
_DCMIN_DTAU = sp.lambdify(_ARGS_TAU, sp.diff(CMIN_SS_EXPR, tau), "numpy")


# ----------------------------------------------------------------------------
# 2. Utilidades numéricas
# ----------------------------------------------------------------------------
def is_equal_rates(ka_: float, ke_: float) -> bool:
    return abs(ka_ - ke_) <= EPS_EQ * max(ka_, ke_)


def bisect(f, a: float, b: float, tol: float = 1e-10, max_iter: int = 200) -> float:
    """Raiz de f em [a,b] por bisseção (f(a) e f(b) com sinais opostos)."""
    fa, fb = f(a), f(b)
    if fa == 0:
        return a
    if fb == 0:
        return b
    if fa * fb > 0:
        raise ValueError("bisect: f(a) e f(b) com o mesmo sinal")
    for _ in range(max_iter):
        m = 0.5 * (a + b)
        fm = f(m)
        if fm == 0 or (b - a) < tol:
            return m
        if fa * fm < 0:
            b, fb = m, fm
        else:
            a, fa = m, fm
    return 0.5 * (a + b)


def _argmax(f, a: float, b: float, n_grid: int = 2001) -> tuple[float, float]:
    """Máximo de f em [a,b]: grade + refinamento por seção áurea."""
    xs = np.linspace(a, b, n_grid)
    ys = f(xs)
    i = int(np.argmax(ys))
    lo, hi = xs[max(i - 1, 0)], xs[min(i + 1, n_grid - 1)]
    g = (math.sqrt(5) - 1) / 2
    c, d = hi - g * (hi - lo), lo + g * (hi - lo)
    for _ in range(80):
        if f(np.array([c]))[0] > f(np.array([d]))[0]:
            hi = d
        else:
            lo = c
        c, d = hi - g * (hi - lo), lo + g * (hi - lo)
    x = 0.5 * (lo + hi)
    return float(x), float(f(np.array([x]))[0])


# ----------------------------------------------------------------------------
# 3. Parâmetros e concentração
# ----------------------------------------------------------------------------
@dataclass(frozen=True)
class PKParams:
    ka: float
    ke: float
    V: float
    F: float
    D: float

    @property
    def equal(self) -> bool:
        return is_equal_rates(self.ka, self.ke)

    @property
    def flip_flop(self) -> bool:
        return self.ka < self.ke and not self.equal

    @property
    def t_half(self) -> float:
        return math.log(2) / self.ke

    @property
    def _a(self):
        return (self.ka, self.ke, self.V, self.F, self.D)


def conc_single(p: PKParams, t_: np.ndarray) -> np.ndarray:
    """C(t) de dose única."""
    t_ = np.asarray(t_, dtype=float)
    if p.equal:
        return p.F * p.D * p.ke * t_ * np.exp(-p.ke * t_) / p.V
    return np.maximum(_f_c(*p._a, t_), 0.0)


def conc_n_doses_abs(p: PKParams, t_abs: np.ndarray, tau_: float, n_doses: int) -> np.ndarray:
    """Concentração em tempo absoluto por superposição de n_doses (dose k em k·tau)."""
    t_abs = np.asarray(t_abs, dtype=float)
    out = np.zeros_like(t_abs)
    for k in range(n_doses):
        dt = t_abs - k * tau_
        m = dt >= 0
        out[m] += conc_single(p, dt[m])
    return out


def conc_ss(p: PKParams, t_: np.ndarray, tau_: float) -> np.ndarray:
    """C_ss(t), 0 <= t <= tau (t desde a última dose)."""
    t_ = np.asarray(t_, dtype=float)
    if p.equal:
        r = math.exp(-p.ke * tau_)
        return (p.F * p.D * p.ke / p.V) * np.exp(-p.ke * t_) * (
            t_ / (1 - r) + tau_ * r / (1 - r) ** 2
        )
    return _f_css(*p._a, t_, tau_)


def conc_n_closed(p: PKParams, t_: np.ndarray, tau_: float, n_doses: int) -> np.ndarray:
    """C_n(t) em forma fechada (t desde a última dose)."""
    t_ = np.asarray(t_, dtype=float)
    if p.equal:  # soma direta
        return sum(conc_single(p, t_ + k * tau_) for k in range(n_doses))
    return _f_cn(*p._a, t_, tau_, n_doses)


# ----------------------------------------------------------------------------
# 4. Dose única
# ----------------------------------------------------------------------------
def single_dose_metrics(p: PKParams) -> dict:
    if p.equal:
        tmax = 1.0 / p.ke
        cmax = p.F * p.D / (math.e * p.V)
        d2 = -p.F * p.D * p.ke**2 / (math.e * p.V)
    else:
        tmax = float(_f_tmax(p.ka, p.ke))
        cmax = float(_f_cmax(*p._a))
        d2 = float(_f_d2c_tmax(*p._a))
    return {
        "tmax": tmax,
        "cmax": cmax,
        "auc": p.F * p.D / (p.V * p.ke),
        "segunda_derivada": d2,
        "t_half": p.t_half,
    }


def estimate_ka(ke_: float, tmax_obs: float) -> float:
    """Resolve ln(ka/ke)/(ka-ke) = Tmax_obs para ka (ka > ke ou flip-flop se tmax_obs > 1/ke).

    g(ka) = ln(ka/ke)/(ka-ke) é decrescente em ka, com g(ke)=1/ke e g(inf)=0.
    Só há solução para ka > ke se tmax_obs < 1/ke; caso contrário a solução é ka < ke (flip-flop).
    """
    if ke_ <= 0 or tmax_obs <= 0:
        raise ValueError("ke e Tmax observado devem ser > 0")

    def g(k):
        return math.log(k / ke_) / (k - ke_) - tmax_obs

    if abs(tmax_obs - 1 / ke_) < 1e-12:
        return ke_
    if tmax_obs < 1 / ke_:
        lo, hi = ke_ * (1 + 1e-9), ke_ * 2
        while g(hi) > 0:
            hi *= 2
            if hi > 1e9:
                raise ValueError("sem solução para ka")
        return bisect(g, lo, hi)
    lo, hi = ke_ / 2, ke_ * (1 - 1e-9)
    while g(lo) < 0:
        lo /= 2
        if lo < 1e-12:
            raise ValueError("sem solução para ka")
    return bisect(g, lo, hi)


# ----------------------------------------------------------------------------
# 5. Estado estacionário
# ----------------------------------------------------------------------------
def cmin_ss(p: PKParams, tau_):
    tau_ = np.asarray(tau_, dtype=float)
    if p.equal:
        return conc_ss(p, tau_, tau_) if tau_.ndim == 0 else np.array(
            [float(conc_ss(p, x, x)) for x in tau_])
    return _f_cmin_ss(*p._a, tau_)


def _peak_ss(p: PKParams, tau_: float) -> tuple[float, float]:
    """(t*, Cmax_ss) para um tau escalar."""
    if not p.equal:
        ts = float(_f_tstar(*p._a, tau_))
        if math.isfinite(ts) and 0 <= ts <= tau_:
            return ts, float(_f_cmax_ss(*p._a, tau_))
    return _argmax(lambda x: conc_ss(p, x, tau_), 0.0, tau_)


def cmax_ss(p: PKParams, tau_):
    arr = np.asarray(tau_, dtype=float)
    if arr.ndim == 0:
        return _peak_ss(p, float(arr))[1]
    return np.array([_peak_ss(p, float(x))[1] for x in arr])


def accumulation(p: PKParams, tau_: float) -> float:
    """R = Cmax,ss / Cmax (ambos calculados da curva)."""
    return _peak_ss(p, tau_)[1] / single_dose_metrics(p)["cmax"]


@dataclass
class TauResult:
    viavel: bool
    tau: float | None = None
    tau_a: float | None = None   # maior tau com Cmin,ss >= C_eficaz
    tau_b: float | None = None   # menor tau com Cmax,ss <= C_toxica
    restricao_ativa: str | None = None
    motivos: list[str] = field(default_factory=list)
    avisos: list[str] = field(default_factory=list)
    monotono: bool = True


def recommend_tau(p: PKParams, c_ef: float, c_tox: float,
                  tau_min: float, tau_max: float) -> TauResult:
    """Maior tau em [tau_min, tau_max] com Cmin,ss >= c_ef e Cmax,ss <= c_tox."""
    res = TauResult(viavel=False)
    grid = np.linspace(tau_min, tau_max, 300)
    cmin_g = np.asarray(cmin_ss(p, grid))
    cmax_g = np.asarray(cmax_ss(p, grid))
    tol = 1e-12 * max(1.0, float(np.max(cmax_g)))
    res.monotono = bool(np.all(np.diff(cmin_g) <= tol) and np.all(np.diff(cmax_g) <= tol))

    f_min = lambda x: float(cmin_ss(p, x)) - c_ef   # noqa: E731
    f_max = lambda x: float(cmax_ss(p, x)) - c_tox  # noqa: E731

    if res.monotono:
        # tau_a
        if cmin_g[0] < c_ef:
            res.motivos.append(
                f"Mesmo com tau = {tau_min:g} h o vale no estado estacionário "
                f"({cmin_g[0]:.4g} mg/L) fica abaixo do limiar eficaz ({c_ef:g} mg/L).")
        elif cmin_g[-1] >= c_ef:
            res.tau_a = tau_max
        else:
            res.tau_a = bisect(f_min, tau_min, tau_max)
        # tau_b
        if cmax_g[-1] > c_tox:
            res.motivos.append(
                f"Mesmo com tau = {tau_max:g} h o pico no estado estacionário "
                f"({cmax_g[-1]:.4g} mg/L) fica acima do limiar tóxico ({c_tox:g} mg/L).")
        elif cmax_g[0] <= c_tox:
            res.tau_b = tau_min
        else:
            res.tau_b = bisect(f_max, tau_min, tau_max)
        if res.tau_a is not None and res.tau_b is not None:
            if res.tau_b <= res.tau_a:
                res.viavel = True
                res.tau = res.tau_a
                res.restricao_ativa = "tau_max" if res.tau_a >= tau_max else "cmin_ss"
            else:
                res.motivos.append(
                    f"Janela vazia: tau precisa ser >= {res.tau_b:.3g} h (pico) e "
                    f"<= {res.tau_a:.3g} h (vale).")
    else:
        res.avisos.append(
            "Cmin,ss/Cmax,ss não são monótonas em tau neste domínio; busca feita em grade "
            "(sem garantia de exatidão da borda).")
        ok = (cmin_g >= c_ef) & (cmax_g <= c_tox)
        if ok.any():
            res.viavel = True
            res.tau = float(grid[np.nonzero(ok)[0][-1]])
            res.restricao_ativa = "indeterminada (busca em grade)"
        else:
            res.motivos.append("Nenhum tau da grade satisfaz as duas restrições.")
    return res


def practical_tau(tau_exact: float, tau_b: float | None, grid=PRACTICAL_GRID_H) -> float | None:
    """Maior valor da grade prática <= tau_exact e >= tau_b."""
    lo = tau_b if tau_b is not None else 0.0
    cands = [g for g in grid if lo - 1e-9 <= g <= tau_exact + 1e-9]
    return float(max(cands)) if cands else None


# ----------------------------------------------------------------------------
# 6. Sensibilidade
# ----------------------------------------------------------------------------
def sensitivity(p: PKParams, tau_: float, c_ef_active: bool) -> dict:
    """Derivadas parciais (e elasticidades) de Cmax,ss, Cmin,ss e tau* em ke, V, CL e ka.

    * ke: V e ka constantes.  * ka: ke e V constantes.
    * V: ke constante.        * CL: V constante (CL = ke*V -> d/dCL = (1/V) d/dke).
    tau* = raiz de Cmin,ss(tau) = C_eficaz  =>  dtau*/dp = -(dCmin/dp)/(dCmin/dtau).
    """
    cmax_v = _peak_ss(p, tau_)[1]
    cmin_v = float(cmin_ss(p, tau_))
    vals = {"ke": p.ke, "ka": p.ka, "V": p.V, "CL": p.ke * p.V}

    def partials(name: str) -> tuple[float, float]:
        if p.equal:  # diferença central (ramo ka == ke)
            h = 1e-5
            def shifted(s):
                kw = dict(ka=p.ka, ke=p.ke, V=p.V, F=p.F, D=p.D)
                if name == "ke":
                    kw["ke"] *= s; kw["ka"] *= s   # mantém ka == ke
                else:
                    kw[name] *= s
                q = PKParams(**kw)
                return float(_peak_ss(q, tau_)[1]), float(cmin_ss(q, tau_))
            up, dn = shifted(1 + h), shifted(1 - h)
            dx = 2 * h * (p.ke if name == "ke" else getattr(p, name))
            return (up[0] - dn[0]) / dx, (up[1] - dn[1]) / dx
        s = _SENS[name]
        return float(s["cmax_ss"](*p._a, tau_)), float(s["cmin_ss"](*p._a, tau_))

    if p.equal:
        dcmin_dtau = (float(cmin_ss(p, tau_ * (1 + 1e-6))) - float(cmin_ss(p, tau_ * (1 - 1e-6)))) / (2e-6 * tau_)
    else:
        dcmin_dtau = float(_DCMIN_DTAU(*p._a, tau_))

    out: dict = {"nota": "derivadas parciais em tau fixo; elasticidade = (df/dp)*(p/f) "
                         "= variação % de f por 1% em p", "parametros": {}}
    base = {}
    for name in ("ke", "ka", "V"):
        base[name] = partials(name)
    base["CL"] = (base["ke"][0] / p.V, base["ke"][1] / p.V)
    for name in ("ke", "ka", "V", "CL"):
        dmax, dmin = base[name]
        entry = {
            "valor": vals[name],
            "d_cmax_ss": dmax,
            "d_cmin_ss": dmin,
            "elasticidade_cmax_ss": dmax * vals[name] / cmax_v,
            "elasticidade_cmin_ss": dmin * vals[name] / cmin_v if cmin_v else None,
            "d_tau": (-dmin / dcmin_dtau) if (c_ef_active and dcmin_dtau != 0) else None,
        }
        out["parametros"][name] = entry
    return out


# ----------------------------------------------------------------------------
# 7. Curvas
# ----------------------------------------------------------------------------
def curve_single(p: PKParams, n_points: int = 200) -> list[dict]:
    t_end = max(6 * p.t_half, 3 * single_dose_metrics(p)["tmax"])
    ts = np.linspace(0, t_end, n_points)
    return [{"t": float(a), "c": float(b)} for a, b in zip(ts, conc_single(p, ts))]


def curve_multi(p: PKParams, tau_: float, n_doses: int | None,
                max_points: int = 600) -> tuple[list[dict], int]:
    """Curva de concentração em tempo absoluto. Retorna (pontos, n de doses mostradas)."""
    if n_doses is None:  # mostra até ~ estado estacionário (5 meias-vidas) e +2 intervalos
        n_show = int(min(max(math.ceil(5 * p.t_half / tau_) + 2, 4), 60))
    else:
        n_show = n_doses
    t_end = n_show * tau_ + (0 if n_doses is None else 0)
    if n_doses is not None:  # mostra a cauda de eliminação após a última dose
        t_end = (n_show - 1) * tau_ + max(tau_, 3 * p.t_half)
    n_pts = int(min(max_points, max(200, 40 * n_show)))
    ts = np.linspace(0, t_end, n_pts)
    cs = conc_n_doses_abs(p, ts, tau_, n_show)
    return [{"t": float(a), "c": float(b)} for a, b in zip(ts, cs)], n_show


def curve_ss_interval(p: PKParams, tau_: float, n_points: int = 120) -> list[dict]:
    ts = np.linspace(0, tau_, n_points)
    return [{"t": float(a), "c": float(b)} for a, b in zip(ts, conc_ss(p, ts, tau_))]


# ----------------------------------------------------------------------------
# 8. Orquestração: /pk/analisar
# ----------------------------------------------------------------------------
def analyze(p: PKParams, c_ef: float, c_tox: float, modo: str,
            tau_h: float | None = None, n_doses: int | None = None,
            tau_min: float = 1.0, tau_max: float = 48.0) -> dict:
    avisos: list[str] = []
    if p.flip_flop:
        avisos.append("flip-flop: ka < ke (a absorção, e não a eliminação, limita a cauda "
                      "terminal; a fórmula de Bateman continua válida).")
    if p.equal:
        avisos.append("ka ≈ ke: usado o ramo separado C(t) = F·D·ke·t·e^(-ke·t)/V.")

    sd = single_dose_metrics(p)
    just: list[str] = []
    just.append(
        f"1) Dose única: dC/dt = 0 dá Tmax = ln(ka/ke)/(ka−ke) = {sd['tmax']:.4g} h e "
        f"Cmax = C(Tmax) = {sd['cmax']:.4g} mg/L. A segunda derivada em Tmax é "
        f"{sd['segunda_derivada']:.4g} (< 0), logo é um MÁXIMO local.")

    result = {
        "dose_unica": sd,
        "regime": None,
        "curva": [],
        "curva_ss": None,
        "sensibilidade": None,
        "justificativa": "",
        "avisos": avisos,
    }

    if modo == "unica":
        result["curva"] = curve_single(p)
        just.append("Modo dose única: não há intervalo τ a otimizar.")
        result["justificativa"] = "\n".join(just)
        return result

    # ---- múltiplas doses ----
    tau_rec: TauResult | None = None
    if tau_h is None:
        tau_rec = recommend_tau(p, c_ef, c_tox, tau_min, tau_max)
        avisos.extend(tau_rec.avisos)
        if n_doses is not None:
            avisos.append("n_doses ignorado na recomendação de τ (feita no estado estacionário); "
                          "usado apenas na curva.")
        if not tau_rec.viavel:
            result["regime"] = {
                "tau_recomendado": None, "tau_pratico": None, "viavel": False,
                "motivos": tau_rec.motivos, "restricao_ativa": None,
                "tau_a_maximo_pelo_vale": tau_rec.tau_a,
                "tau_b_minimo_pelo_pico": tau_rec.tau_b,
                "cmax_ss": None, "cmin_ss": None, "acumulo": None,
            }
            result["curva"] = curve_single(p)
            just.append("2) Janela inviável: " + " ".join(tau_rec.motivos) +
                        " Nenhum τ é recomendado.")
            result["justificativa"] = "\n".join(just)
            return result
        tau_use = tau_rec.tau
    else:
        tau_use = tau_h

    pk_t, cmax_v = _peak_ss(p, tau_use)
    cmin_v = float(cmin_ss(p, tau_use))
    tol = 1e-9  # tolerância relativa: no ótimo o vale está SOBRE a borda (Cmin,ss = C_eficaz)
    ok_min = cmin_v >= c_ef * (1 - tol)
    ok_max = cmax_v <= c_tox * (1 + tol)
    regime = {
        "tau_avaliado": tau_use,
        "tau_recomendado": tau_rec.tau if tau_rec else None,
        "tau_pratico": None,
        "tau_a_maximo_pelo_vale": tau_rec.tau_a if tau_rec else None,
        "tau_b_minimo_pelo_pico": tau_rec.tau_b if tau_rec else None,
        "cmax_ss": cmax_v,
        "tmax_ss": pk_t,
        "cmin_ss": cmin_v,
        "acumulo": cmax_v / sd["cmax"],
        "viavel": bool(ok_min and ok_max),
        "restricao_ativa": tau_rec.restricao_ativa if tau_rec else None,
        "atende_eficacia": bool(ok_min),
        "atende_seguranca": bool(ok_max),
    }
    if tau_rec:
        regime["tau_pratico"] = practical_tau(tau_rec.tau, tau_rec.tau_b)
        if regime["tau_pratico"] is not None and regime["tau_pratico"] != tau_rec.tau:
            qp = _peak_ss(p, regime["tau_pratico"])[1]
            regime["pratico_cmax_ss"] = qp
            regime["pratico_cmin_ss"] = float(cmin_ss(p, regime["tau_pratico"]))
        if regime["tau_pratico"] is None:
            avisos.append("Nenhum valor da grade prática "
                          f"{list(PRACTICAL_GRID_H)} h cabe na janela viável; use o τ exato.")
        if tau_rec.restricao_ativa == "tau_max":
            avisos.append(f"As restrições são satisfeitas em todo o domínio; τ limitado pelo "
                          f"máximo configurado ({tau_max:g} h), não por um limiar.")
    else:
        if not ok_min:
            avisos.append(f"Vale no estado estacionário ({cmin_v:.4g} mg/L) abaixo do limiar "
                          f"eficaz ({c_ef:g} mg/L) com τ = {tau_use:g} h.")
        if not ok_max:
            avisos.append(f"Pico no estado estacionário ({cmax_v:.4g} mg/L) acima do limiar "
                          f"tóxico ({c_tox:g} mg/L) com τ = {tau_use:g} h.")

    # n doses finitas
    if n_doses is not None:
        last = np.linspace(0, tau_use, 400)
        cn = conc_n_closed(p, last, tau_use, n_doses)
        regime["n_doses"] = n_doses
        regime["cmax_n"] = float(np.max(cn))
        regime["cmin_n"] = float(cn[-1])

    curva, n_show = curve_multi(p, tau_use, n_doses)
    result["curva"] = curva
    result["curva_ss"] = curve_ss_interval(p, tau_use)
    result["regime"] = regime
    result["sensibilidade"] = sensitivity(
        p, tau_use, c_ef_active=bool(tau_rec and tau_rec.restricao_ativa == "cmin_ss"))

    # justificativa
    if tau_rec:
        just.append(
            "2) Estado estacionário: Cmin,ss(τ) = C_ss(τ) e Cmax,ss(τ) = C_ss(t*) com "
            "t* = ln[ka(1−e^(−ke·τ)) / (ke(1−e^(−ka·τ)))]/(ka−ke). Ambos decrescem com τ "
            f"({'verificado numericamente' if tau_rec.monotono else 'NÃO monótonos: ver avisos'}).")
        just.append(
            f"3) Vale ≥ {c_ef:g} mg/L impõe τ ≤ {tau_rec.tau_a:.4g} h; "
            f"pico ≤ {c_tox:g} mg/L impõe τ ≥ {tau_rec.tau_b:.4g} h. "
            f"Janela viável: [{tau_rec.tau_b:.4g}, {tau_rec.tau_a:.4g}] h.")
        if tau_rec.restricao_ativa == "cmin_ss":
            just.append(
                f"4) Como Cmin,ss é estritamente decrescente em τ, f(τ)=Cmin,ss(τ) não tem ponto "
                f"crítico interior (f'(τ) < 0): o maior τ viável está na BORDA da restrição, "
                f"onde Cmin,ss(τ) = {c_ef:g} mg/L. Recomendado τ = {tau_rec.tau:.4g} h "
                f"(Cmax,ss = {cmax_v:.4g} mg/L, Cmin,ss = {cmin_v:.4g} mg/L, "
                f"acúmulo R = {regime['acumulo']:.3g}).")
        else:
            just.append(f"4) A restrição de vale não se torna ativa antes do limite do domínio; "
                        f"τ = {tau_rec.tau:.4g} h.")
    else:
        just.append(
            f"2) Esquema avaliado τ = {tau_use:g} h: Cmin,ss = {cmin_v:.4g} mg/L "
            f"({'≥' if ok_min else '<'} {c_ef:g}), Cmax,ss = {cmax_v:.4g} mg/L "
            f"({'≤' if ok_max else '>'} {c_tox:g}).")
    result["justificativa"] = "\n".join(just)
    return result
