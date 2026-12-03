import os
from contextlib import closing
from datetime import UTC, datetime, timedelta

import jwt
from fastapi import APIRouter, Depends, HTTPException
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pwdlib import PasswordHash
from pydantic import BaseModel, Field, SecretStr

from app.backend.database import obtener_conexion


router = APIRouter(prefix="/api/v1/auth", tags=["Autenticación"])
hash_contrasenas = PasswordHash.recommended()
hash_auxiliar = hash_contrasenas.hash("valor-auxiliar-de-verificacion")


class DatosIngreso(BaseModel):
    correo: str = Field(min_length=1, max_length=254)
    contrasena: SecretStr


@router.post("/login")
def iniciar_sesion(datos: DatosIngreso):
    clave_firma = os.environ.get("HERIDASAPP_CLAVE_SESION")
    if not clave_firma:
        raise HTTPException(503, "Falta configurar la clave de sesión del servidor.")

    with closing(obtener_conexion()) as conexion:
        usuario = conexion.execute(
            """
            SELECT u.id, u.nombre, u.rol, u.institucion_id,
                   u.contrasena_hash, u.activo, i.activa AS institucion_activa
            FROM usuarios AS u
            LEFT JOIN instituciones AS i ON i.id = u.institucion_id
            WHERE u.correo = ?
            """,
            (datos.correo.strip(),),
        ).fetchone()

    hash_guardado = usuario["contrasena_hash"] if usuario else hash_auxiliar
    contrasena_valida = hash_contrasenas.verify(
        datos.contrasena.get_secret_value(), hash_guardado
    )

    if (
        usuario is None
        or not contrasena_valida
        or not usuario["activo"]
        or (usuario["institucion_id"] is not None and not usuario["institucion_activa"])
    ):
        raise HTTPException(401, "Credenciales inválidas o cuenta no disponible.")

    ahora = datetime.now(UTC)
    token = jwt.encode(
        {
            "sub": str(usuario["id"]),
            "iat": ahora,
            "exp": ahora + timedelta(minutes=30),
        },
        clave_firma,
        algorithm="HS256",
    )

    return {
        "access_token": token,
        "token_type": "bearer",
        "usuario": {
            "id": usuario["id"],
            "nombre": usuario["nombre"],
            "rol": usuario["rol"],
            "institucion_id": usuario["institucion_id"],
        },
    }

bearer = HTTPBearer(auto_error=False)


def obtener_usuario_actual(
    credenciales: HTTPAuthorizationCredentials | None = Depends(bearer),
):
    error_sesion = HTTPException(
        status_code=401,
        detail="Inicia sesión para continuar.",
        headers={"WWW-Authenticate": "Bearer"},
    )

    if credenciales is None:
        raise error_sesion

    clave_firma = os.environ.get("HERIDASAPP_CLAVE_SESION")
    if not clave_firma:
        raise HTTPException(503, "Falta configurar la clave de sesión del servidor.")

    try:
        datos_token = jwt.decode(
            credenciales.credentials,
            clave_firma,
            algorithms=["HS256"],
            options={"require": ["sub", "iat", "exp"]},
        )
        usuario_id = int(datos_token["sub"])
    except (jwt.InvalidTokenError, ValueError, TypeError) as error:
        raise error_sesion from error

    with closing(obtener_conexion()) as conexion:
        usuario = conexion.execute(
            """
            SELECT u.id, u.rol, u.institucion_id,
                   u.activo, i.activa AS institucion_activa
            FROM usuarios AS u
            LEFT JOIN instituciones AS i ON i.id = u.institucion_id
            WHERE u.id = ?
            """,
            (usuario_id,),
        ).fetchone()

    if (
        usuario is None
        or not usuario["activo"]
        or (usuario["institucion_id"] is not None and not usuario["institucion_activa"])
    ):
        raise error_sesion

    return dict(usuario)