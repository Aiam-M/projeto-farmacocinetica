"""FastAPI do pk-service. Não acessa banco: recebe parâmetros prontos e devolve resultados."""
from __future__ import annotations

import logging
import time
from typing import Literal, Optional

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field, model_validator

import pk_model as pk

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
log = logging.getLogger("pk-service")

app = FastAPI(title="pk-service", version=pk.MODEL_VERSION)


class AnalisarIn(BaseModel):
    """Parâmetros JÁ ajustados ao paciente. Unidades explícitas nos nomes."""
    V_L: float = Field(gt=0, description="Volume de distribuição do paciente [L]")
    ke_1_h: float = Field(gt=0, description="Constante de eliminação [1/h]")
    ka_1_h: float = Field(gt=0, description="Constante de absorção [1/h]")
    F: float = Field(gt=0, le=1, description="Biodisponibilidade [0<F<=1]")
    dose_mg: float = Field(gt=0, description="Dose [mg]")
    c_eficaz_mg_l: float = Field(gt=0, description="Limiar eficaz (vale mínimo) [mg/L]")
    c_toxica_mg_l: float = Field(gt=0, description="Limiar tóxico (pico máximo) [mg/L]")
    modo: Literal["unica", "multipla"]
    tau_h: Optional[float] = Field(default=None, gt=0, description="Intervalo [h]; null = recomendar")
    n_doses: Optional[int] = Field(default=None, ge=1, le=1000,
                                   description="null = estado estacionário")
    tau_min_h: float = Field(default=1.0, gt=0)
    tau_max_h: float = Field(default=48.0, gt=0)

    @model_validator(mode="after")
    def _checks(self):
        if self.c_eficaz_mg_l >= self.c_toxica_mg_l:
            raise ValueError("c_eficaz_mg_l deve ser menor que c_toxica_mg_l")
        if self.tau_min_h >= self.tau_max_h:
            raise ValueError("tau_min_h deve ser menor que tau_max_h")
        return self


@app.get("/health")
def health():
    return {"status": "ok", "modelo": pk.MODEL_VERSION}


@app.post("/pk/analisar")
def analisar(req: AnalisarIn):
    t0 = time.perf_counter()
    p = pk.PKParams(ka=req.ka_1_h, ke=req.ke_1_h, V=req.V_L, F=req.F, D=req.dose_mg)
    log.info("analisar entrada=%s", req.model_dump())
    out = pk.analyze(
        p, req.c_eficaz_mg_l, req.c_toxica_mg_l, req.modo,
        tau_h=req.tau_h, n_doses=req.n_doses,
        tau_min=req.tau_min_h, tau_max=req.tau_max_h,
    )
    out["versao_modelo"] = pk.MODEL_VERSION
    dt = (time.perf_counter() - t0) * 1000
    reg = out.get("regime") or {}
    log.info("analisar ok viavel=%s tau=%s tempo_ms=%.1f", reg.get("viavel"),
             reg.get("tau_recomendado"), dt)
    return out


@app.exception_handler(Exception)
async def unhandled(_: Request, exc: Exception):
    log.exception("erro não tratado")
    return JSONResponse(status_code=500, content={"erro": "falha interna no cálculo",
                                                  "detalhe": str(exc)})
