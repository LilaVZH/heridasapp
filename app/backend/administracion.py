import sqlite3
from contextlib import closing
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, ConfigDict, Field, SecretStr, field_validator

from app.backend.database import obtener_conexion
from app.backend.seguridad import hash_contrasenas, obtener_usuario_actual


router = APIRouter(prefix="/api/v1/admin", tags=["Administración"])
CAMPOS_INSTITUCION = "id, nombre, identificacion, direccion, telefono, correo, activa"
CAMPOS_USUARIO = "id, institucion_id, correo, nombre, rol, activo"


class InstitucionDatos(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True)
    nombre: str = Field(min_length=1, max_length=150)
    identificacion: str | None = Field(default=None, max_length=50)
    direccion: str | None = Field(default=None, max_length=200)
    telefono: str | None = Field(default=None, max_length=35)
    correo: str | None = Field(default=None, max_length=254)


class CuentaDatos(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True)
    nombre: str = Field(min_length=1, max_length=150)
    correo: str = Field(min_length=3, max_length=254, pattern=r"^[^\s@]+@[^\s@]+\.[^\s@]+$")
    contrasena: SecretStr = Field(min_length=12, max_length=128)


class PersonalDatos(CuentaDatos):
    rol: Literal["medico", "enfermero"]


class AdministradorDatos(CuentaDatos):
    institucion_id: int = Field(gt=0)


class EstadoCuenta(BaseModel):
    activo: bool


def solo_sistema(usuario: dict = Depends(obtener_usuario_actual)):
    if usuario["rol"] != "admin_sistema":
        raise HTTPException(403, "Operación reservada a administración del sistema.")
    return usuario


def solo_institucion(usuario: dict = Depends(obtener_usuario_actual)):
    if usuario["rol"] != "admin_institucion":
        raise HTTPException(403, "Operación reservada a administración institucional.")
    return usuario


def registrar_evento(conexion, actor_id, institucion_id, accion, objeto_id):
    conexion.execute(
        """
        INSERT INTO auditoria_admin (actor_id, institucion_id, accion, objeto_id)
        VALUES (?, ?, ?, ?)
        """,
        (actor_id, institucion_id, accion, objeto_id),
    )


def consultar_institucion(conexion, institucion_id):
    fila = conexion.execute(
        f"SELECT {CAMPOS_INSTITUCION} FROM instituciones WHERE id = ?", (institucion_id,)
    ).fetchone()
    if fila is None:
        raise HTTPException(404, "Institución no encontrada.")
    return dict(fila)


def crear_cuenta(datos, rol, institucion_id, actor):
    contrasena_hash = hash_contrasenas.hash(datos.contrasena.get_secret_value())
    try:
        with closing(obtener_conexion()) as conexion, conexion:
            if not consultar_institucion(conexion, institucion_id)["activa"]:
                raise HTTPException(409, "La institución está deshabilitada.")
            id_cuenta = conexion.execute(
                """
                INSERT INTO usuarios (institucion_id, correo, nombre, contrasena_hash, rol)
                VALUES (?, ?, ?, ?, ?)
                """,
                (institucion_id, datos.correo.lower(), datos.nombre, contrasena_hash, rol),
            ).lastrowid
            registrar_evento(conexion, actor["id"], institucion_id, "cuenta_creada", id_cuenta)
            return dict(conexion.execute(
                f"SELECT {CAMPOS_USUARIO} FROM usuarios WHERE id = ?", (id_cuenta,)
            ).fetchone())
    except sqlite3.IntegrityError as error:
        raise HTTPException(409, "Ese correo no está disponible.") from error


def cambiar_estado(cuenta_id, datos, actor, sistema):
    with closing(obtener_conexion()) as conexion, conexion:
        if sistema:
            filtro = "rol = 'admin_institucion'"
            parametros = (cuenta_id,)
        else:
            filtro = "rol IN ('medico', 'enfermero') AND institucion_id = ?"
            parametros = (cuenta_id, actor["institucion_id"])
        fila = conexion.execute(
            f"SELECT {CAMPOS_USUARIO} FROM usuarios WHERE id = ? AND {filtro}",
            parametros,
        ).fetchone()
        if fila is None:
            raise HTTPException(404, "Cuenta no encontrada.")
        cuenta = dict(fila)
        if bool(cuenta["activo"]) != datos.activo:
            conexion.execute("UPDATE usuarios SET activo = ? WHERE id = ?", (datos.activo, cuenta_id))
            accion = "cuenta_habilitada" if datos.activo else "cuenta_deshabilitada"
            registrar_evento(conexion, actor["id"], cuenta["institucion_id"], accion, cuenta_id)
        cuenta["activo"] = int(datos.activo)
        return cuenta


@router.get("/instituciones")
def listar_instituciones(actor: dict = Depends(solo_sistema)):
    with closing(obtener_conexion()) as conexion:
        return [dict(fila) for fila in conexion.execute(
            f"SELECT {CAMPOS_INSTITUCION} FROM instituciones ORDER BY nombre, id"
        )]


@router.post("/instituciones", status_code=201)
def registrar_institucion(datos: InstitucionDatos, actor: dict = Depends(solo_sistema)):
    with closing(obtener_conexion()) as conexion, conexion:
        institucion_id = conexion.execute(
            "INSERT INTO instituciones (nombre, identificacion, direccion, telefono, correo) "
            "VALUES (?, ?, ?, ?, ?)",
            (datos.nombre, datos.identificacion, datos.direccion, datos.telefono, datos.correo),
        ).lastrowid
        registrar_evento(conexion, actor["id"], institucion_id, "institucion_creada", institucion_id)
        return consultar_institucion(conexion, institucion_id)


@router.get("/mi-institucion")
def leer_mi_institucion(actor: dict = Depends(solo_institucion)):
    with closing(obtener_conexion()) as conexion:
        return consultar_institucion(conexion, actor["institucion_id"])


@router.put("/mi-institucion")
def actualizar_mi_institucion(datos: InstitucionDatos, actor: dict = Depends(solo_institucion)):
    institucion_id = actor["institucion_id"]
    with closing(obtener_conexion()) as conexion, conexion:
        conexion.execute(
            "UPDATE instituciones SET nombre = ?, identificacion = ?, direccion = ?, "
            "telefono = ?, correo = ? WHERE id = ?",
            (datos.nombre, datos.identificacion, datos.direccion, datos.telefono,
             datos.correo, institucion_id),
        )
        registrar_evento(conexion, actor["id"], institucion_id, "institucion_editada", institucion_id)
        return consultar_institucion(conexion, institucion_id)


@router.get("/administradores")
def listar_administradores(actor: dict = Depends(solo_sistema)):
    with closing(obtener_conexion()) as conexion:
        return [dict(fila) for fila in conexion.execute(
            f"SELECT {CAMPOS_USUARIO} FROM usuarios WHERE rol = 'admin_institucion' ORDER BY nombre, id"
        )]


@router.post("/administradores", status_code=201)
def registrar_administrador(datos: AdministradorDatos, actor: dict = Depends(solo_sistema)):
    return crear_cuenta(datos, "admin_institucion", datos.institucion_id, actor)


@router.put("/administradores/{cuenta_id}/estado")
def estado_administrador(cuenta_id: int, datos: EstadoCuenta, actor: dict = Depends(solo_sistema)):
    return cambiar_estado(cuenta_id, datos, actor, sistema=True)


@router.get("/personal")
def listar_personal(actor: dict = Depends(solo_institucion)):
    with closing(obtener_conexion()) as conexion:
        return [dict(fila) for fila in conexion.execute(
            f"SELECT {CAMPOS_USUARIO} FROM usuarios "
            "WHERE institucion_id = ? AND rol IN ('medico', 'enfermero') ORDER BY nombre, id",
            (actor["institucion_id"],),
        )]


@router.post("/personal", status_code=201)
def registrar_personal(datos: PersonalDatos, actor: dict = Depends(solo_institucion)):
    return crear_cuenta(datos, datos.rol, actor["institucion_id"], actor)


@router.put("/personal/{cuenta_id}/estado")
def estado_personal(cuenta_id: int, datos: EstadoCuenta, actor: dict = Depends(solo_institucion)):
    return cambiar_estado(cuenta_id, datos, actor, sistema=False)


@router.get("/auditoria")
def consultar_auditoria(actor: dict = Depends(obtener_usuario_actual)):
    if actor["rol"] == "admin_sistema":
        filtro, parametros = "", ()
    elif actor["rol"] == "admin_institucion":
        filtro, parametros = "WHERE institucion_id = ?", (actor["institucion_id"],)
    else:
        raise HTTPException(403, "Operación reservada a administración.")
    with closing(obtener_conexion()) as conexion:
        return [dict(fila) for fila in conexion.execute(
            f"SELECT id, actor_id, institucion_id, accion, objeto_id, fecha_creacion "
            f"FROM auditoria_admin {filtro} ORDER BY id DESC LIMIT 100", parametros
        )]
