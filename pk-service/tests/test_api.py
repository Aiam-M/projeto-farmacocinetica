import sys, pathlib

import pytest
from fastapi.testclient import TestClient

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
from api import app

client = TestClient(app)

BODY = dict(V_L=34.0, ke_1_h=0.33, ka_1_h=1.5, F=0.9, dose_mg=25,
            c_eficaz_mg_l=0.01, c_toxica_mg_l=0.5, modo="multipla")


def test_health():
    r = client.get("/health")
    assert r.status_code == 200 and r.json()["status"] == "ok"


def test_analisar_ok():
    r = client.post("/pk/analisar", json=BODY)
    assert r.status_code == 200
    j = r.json()
    for k in ("dose_unica", "regime", "curva", "sensibilidade", "justificativa", "avisos",
              "versao_modelo"):
        assert k in j
    assert j["regime"]["viavel"] is True


def test_analisar_inviavel():
    r = client.post("/pk/analisar", json={**BODY, "c_eficaz_mg_l": 1e6, "c_toxica_mg_l": 2e6})
    assert r.status_code == 200
    reg = r.json()["regime"]
    assert reg["viavel"] is False and reg["tau_recomendado"] is None and reg["motivos"]


@pytest.mark.parametrize("campo,valor", [("V_L", 0), ("ke_1_h", -1), ("ka_1_h", 0), ("F", 1.5),
                                         ("F", 0), ("dose_mg", 0), ("modo", "x")])
def test_validacao_422(campo, valor):
    r = client.post("/pk/analisar", json={**BODY, campo: valor})
    assert r.status_code == 422


def test_limiares_invertidos_422():
    r = client.post("/pk/analisar", json={**BODY, "c_eficaz_mg_l": 1, "c_toxica_mg_l": 0.5})
    assert r.status_code == 422
