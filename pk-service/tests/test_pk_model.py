import math
import sys, pathlib

import numpy as np
import pytest
import sympy as sp

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
import pk_model as pk
from pk_model import PKParams


def P(ka=2.0, ke=1.0, V=10.0, F=1.0, D=100.0):
    return PKParams(ka=ka, ke=ke, V=V, F=F, D=D)


# ---------- analítico ----------
def test_tmax_ka2_ke1_is_ln2():
    assert pk.single_dose_metrics(P())["tmax"] == pytest.approx(math.log(2), rel=1e-12)


def test_cmax_closed_form():
    p = P(ka=1.5, ke=0.3, V=30, F=0.8, D=50)
    expected = (p.F * p.D / p.V) * (p.ka / p.ke) ** (-p.ke / (p.ka - p.ke))
    assert pk.single_dose_metrics(p)["cmax"] == pytest.approx(expected, rel=1e-12)


def test_derivative_zero_at_tmax_symbolic():
    # dC/dt(Tmax) == 0 verificado simbolicamente com valores racionais
    vals = {pk.ka: sp.Rational(2), pk.ke: sp.Rational(1), pk.V: 10, pk.F: 1, pk.D: 100}
    expr = pk.dC.subs(pk.t, pk.TMAX_EXPR).subs(vals)
    assert sp.simplify(expr) == 0


@pytest.mark.parametrize("ka,ke", [(2, 1), (5, 0.2), (0.5, 2), (0.3, 1.0)])
def test_second_derivative_negative(ka, ke):
    # inclui flip-flop (ka < ke)
    assert pk.single_dose_metrics(P(ka=ka, ke=ke))["segunda_derivada"] < 0


def test_auc_numeric_and_closed_form():
    p = P(ka=1.2, ke=0.25, V=20, F=0.9, D=80)
    ts = np.linspace(0, 400, 400001)
    num = np.trapezoid(pk.conc_single(p, ts), ts)
    assert num == pytest.approx(pk.single_dose_metrics(p)["auc"], rel=1e-5)
    assert pk.single_dose_metrics(p)["t_half"] == pytest.approx(math.log(2) / 0.25)


# ---------- caso ka == ke ----------
def test_equal_rates_branch():
    p = P(ka=0.7, ke=0.7)
    m = pk.single_dose_metrics(p)
    assert m["tmax"] == pytest.approx(1 / 0.7)
    assert m["cmax"] == pytest.approx(p.F * p.D / (math.e * p.V))
    assert m["segunda_derivada"] < 0
    ts = np.linspace(0, 20, 20001)
    assert pk.conc_single(p, ts).max() == pytest.approx(m["cmax"], rel=1e-6)


def test_near_equal_continuity():
    a = pk.single_dose_metrics(P(ka=0.7, ke=0.7))
    b = pk.single_dose_metrics(P(ka=0.7 * (1 + 1e-3), ke=0.7))
    assert b["cmax"] == pytest.approx(a["cmax"], rel=1e-2)
    assert b["tmax"] == pytest.approx(a["tmax"], rel=1e-2)


def test_equal_rates_steady_state_matches_sum():
    p = P(ka=0.7, ke=0.7)
    tau = 8.0
    ts = np.linspace(0, tau, 50)
    brute = sum(pk.conc_single(p, ts + k * tau) for k in range(400))
    assert pk.conc_ss(p, ts, tau) == pytest.approx(brute, rel=1e-8)


# ---------- múltiplas doses ----------
@pytest.mark.parametrize("ka,ke,tau", [(2, 1, 4), (1.2, 0.25, 12), (0.4, 1.5, 6), (3, 0.05, 24)])
def test_closed_form_vs_superposition_loop(ka, ke, tau):
    p = P(ka=ka, ke=ke)
    ts = np.linspace(0, tau, 40)
    # soma de doses n=0..50 (t desde a última): dose j foi dada (j) intervalos antes
    n_doses = 51
    brute = sum(pk.conc_single(p, ts + j * tau) for j in range(n_doses))
    closed_n = pk.conc_n_closed(p, ts, tau, n_doses)
    assert closed_n == pytest.approx(brute, rel=1e-9, abs=1e-12)
    # C_ss é o limite
    brute_inf = sum(pk.conc_single(p, ts + j * tau) for j in range(20000))
    assert pk.conc_ss(p, ts, tau) == pytest.approx(brute_inf, rel=1e-7, abs=1e-10)


def test_trough_equals_css_at_zero_and_tau():
    p = P(ka=1.2, ke=0.25)
    tau = 12.0
    assert float(pk.conc_ss(p, np.array(0.0), tau)) == pytest.approx(
        float(pk.conc_ss(p, np.array(tau), tau)), rel=1e-10)


@pytest.mark.parametrize("ka,ke,tau", [(2, 1, 4), (1.2, 0.25, 12), (0.4, 1.5, 6)])
def test_peak_time_formula_is_numeric_max(ka, ke, tau):
    p = P(ka=ka, ke=ke)
    ts = np.linspace(0, tau, 200001)
    c = pk.conc_ss(p, ts, tau)
    t_star, cmax = pk._peak_ss(p, tau)
    assert cmax == pytest.approx(c.max(), rel=1e-9)
    assert t_star == pytest.approx(ts[c.argmax()], abs=1e-3)


def test_accumulation_at_least_one():
    p = P(ka=1.2, ke=0.25)
    assert pk.accumulation(p, 12.0) >= 1.0
    assert pk.accumulation(p, 100.0) == pytest.approx(1.0, rel=1e-3)


# ---------- propriedades ----------
def test_properties():
    p = P(ka=1.3, ke=0.4)
    ts = np.linspace(0, 40, 2001)
    c = pk.conc_single(p, ts)
    assert c[0] == pytest.approx(0.0, abs=1e-15)
    assert (c >= 0).all()
    # Cmax cresce com D
    assert pk.single_dose_metrics(P(D=200))["cmax"] > pk.single_dose_metrics(P(D=100))["cmax"]
    # AUC cresce quando ke cai
    assert (pk.single_dose_metrics(P(ke=0.5, ka=2))["auc"]
            > pk.single_dose_metrics(P(ke=1.0, ka=2))["auc"])


def test_cmin_cmax_decrease_with_tau():
    p = P(ka=1.2, ke=0.25)
    taus = np.linspace(1, 48, 200)
    assert (np.diff(pk.cmin_ss(p, taus)) < 0).all()
    assert (np.diff(pk.cmax_ss(p, taus)) < 0).all()


# ---------- otimização de tau ----------
def test_recommend_tau_on_cmin_boundary():
    p = P(ka=1.2, ke=0.25, V=30, F=1, D=100)
    # escolhe limiares a partir de um tau conhecido
    c_ef = float(pk.cmin_ss(p, 10.0))
    c_tox = float(pk.cmax_ss(p, 4.0)) * 1.01
    r = pk.recommend_tau(p, c_ef, c_tox, 1, 48)
    assert r.viavel and r.restricao_ativa == "cmin_ss"
    assert r.tau == pytest.approx(10.0, abs=1e-6)
    assert float(pk.cmin_ss(p, r.tau)) == pytest.approx(c_ef, rel=1e-8)
    assert r.tau_b < r.tau_a


def test_recommend_tau_infeasible_window():
    p = P(ka=1.2, ke=0.25, V=30, F=1, D=100)
    c_ef = float(pk.cmin_ss(p, 4.0))     # tau_a = 4
    c_tox = float(pk.cmax_ss(p, 10.0))   # tau_b = 10
    r = pk.recommend_tau(p, c_ef, c_tox, 1, 48)
    assert not r.viavel and r.tau is None and r.motivos


def test_recommend_tau_trough_unreachable():
    p = P(D=1.0)
    r = pk.recommend_tau(p, 1e6, 2e6, 1, 48)
    assert not r.viavel


def test_recommend_tau_domain_limit():
    p = P(ka=1.2, ke=0.25, V=30, F=1, D=100)
    r = pk.recommend_tau(p, 1e-9, 1e9, 1, 48)
    assert r.viavel and r.tau == 48 and r.restricao_ativa == "tau_max"


def test_practical_grid():
    assert pk.practical_tau(13.7, 5.0) == 12
    assert pk.practical_tau(13.7, 13.0) is None
    assert pk.practical_tau(26, 3) == 24


# ---------- bordas ----------
@pytest.mark.parametrize("tau", [0.01, 0.1, 500.0])
def test_extreme_tau_finite(tau):
    p = P(ka=1.2, ke=0.25)
    assert math.isfinite(float(pk.cmin_ss(p, tau)))
    assert math.isfinite(float(pk.cmax_ss(p, tau)))


def test_flip_flop_warning_and_values():
    p = P(ka=0.2, ke=1.0)
    out = pk.analyze(p, 0.01, 100, "multipla")
    assert any("flip-flop" in a for a in out["avisos"])
    assert out["dose_unica"]["cmax"] > 0


def test_estimate_ka_roundtrip():
    for ka, ke in [(2.0, 1.0), (1.2, 0.25), (0.3, 1.0)]:
        tmax = pk.single_dose_metrics(P(ka=ka, ke=ke))["tmax"]
        assert pk.estimate_ka(ke, tmax) == pytest.approx(ka, rel=1e-6)


# ---------- sensibilidade ----------
def test_sensitivity_matches_finite_difference():
    p = P(ka=1.2, ke=0.25, V=30, F=0.9, D=100)
    tau = 10.0
    s = pk.sensitivity(p, tau, c_ef_active=True)["parametros"]
    h = 1e-6
    for name in ("ke", "ka", "V"):
        def f(x):
            kw = dict(ka=p.ka, ke=p.ke, V=p.V, F=p.F, D=p.D); kw[name] = x
            q = PKParams(**kw)
            return pk._peak_ss(q, tau)[1], float(pk.cmin_ss(q, tau))
        x0 = getattr(p, name)
        up, dn = f(x0 * (1 + h)), f(x0 * (1 - h))
        assert s[name]["d_cmax_ss"] == pytest.approx((up[0] - dn[0]) / (2 * h * x0), rel=1e-5)
        assert s[name]["d_cmin_ss"] == pytest.approx((up[1] - dn[1]) / (2 * h * x0), rel=1e-5)
    # dtau/dke: maior ke => vale cai => tau* diminui
    assert s["ke"]["d_tau"] < 0


def test_analyze_structure_multiple():
    p = P(ka=1.2, ke=0.25, V=30, F=1, D=100)
    c_ef = float(pk.cmin_ss(p, 10.0))
    c_tox = float(pk.cmax_ss(p, 2.0))
    out = pk.analyze(p, c_ef, c_tox, "multipla")
    assert out["regime"]["viavel"] and out["regime"]["tau_recomendado"] == pytest.approx(10, abs=1e-6)
    assert out["regime"]["tau_pratico"] == 8.0
    assert "BORDA" in out["justificativa"] and "MÁXIMO" in out["justificativa"]
    assert out["curva"] and out["sensibilidade"]
    assert out["curva"][0]["c"] == 0.0


def test_analyze_n_doses_and_given_tau():
    p = P(ka=1.2, ke=0.25, V=30, F=1, D=100)
    out = pk.analyze(p, 0.1, 10, "multipla", tau_h=12, n_doses=3)
    assert out["regime"]["n_doses"] == 3
    assert out["regime"]["cmax_n"] < out["regime"]["cmax_ss"]


def test_analyze_single():
    out = pk.analyze(P(), 0.1, 10, "unica")
    assert out["regime"] is None and len(out["curva"]) > 10
