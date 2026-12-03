from datetime import date, datetime
from typing import Literal
from zoneinfo import ZoneInfo

from pydantic import BaseModel, ConfigDict, Field, field_validator


def hoy_colombia():
    return datetime.now(ZoneInfo("America/Bogota")).date()


class PacienteCrear(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True)
    codigo: str | None = Field(
        default=None,
        min_length=1,
        max_length=50,
        description="Opcional en el alta. Si se omite, el servidor asigna el código.",
    )

    nombre: str | None = Field(
        default=None,
        max_length=150,
    )
    documento: str | None = Field(default=None, max_length=40)
    fecha_nacimiento: date | None = None
    genero: str | None = Field(default=None, max_length=40)
    telefono: str | None = Field(default=None, max_length=35)

    @field_validator("fecha_nacimiento")
    @classmethod
    def evitar_fecha_futura(cls, valor):
        if valor and valor > hoy_colombia():
            raise ValueError("La fecha de nacimiento no puede ser futura.")
        return valor


class HeridaCrear(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True)
    ubicacion: str = Field(
        min_length=1,
        max_length=150,
        description="Por ejemplo: pie derecho, talón izquierdo.",
    )

    notas: str | None = Field(
        default=None,
        max_length=1000,
    )
    estado: Literal["activa", "en seguimiento", "cicatrizacion", "cerrada"] = "activa"
    fecha_registro: date = Field(default_factory=hoy_colombia)

    @field_validator("fecha_registro")
    @classmethod
    def evitar_fecha_futura(cls, valor):
        if valor > hoy_colombia():
            raise ValueError("La fecha de registro no puede ser futura.")
        return valor
    
