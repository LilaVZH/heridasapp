from contextlib import asynccontextmanager
from contextlib import closing
from fastapi import Depends
from app.backend.database import obtener_conexion
from app.backend.seguridad import obtener_usuario_actual
from fastapi import FastAPI
from app.backend.database import listar_historial_clinico

import sqlite3
import math
from app.backend.esquemas import HeridaCrear, PacienteCrear
from app.backend.seguridad import router as router_seguridad
from app.backend.administracion import router as router_administracion
from shutil import rmtree
from uuid import UUID, uuid4

from starlette.concurrency import run_in_threadpool

from app.backend.config import INPUT_DIR
from app.backend.database import guardar_evaluacion_clinica

from app.backend.database import (
    crear_herida,
    crear_paciente,
    inicializar_base_datos,
    listar_heridas_paciente,
    listar_pacientes,
    paciente_existe,
    herida_existe,
    listar_evaluaciones_herida,
    registrar_evaluacion,
)

from app.backend.modelos import DEVICE, cargar_todos_los_modelos

from fastapi import File, Form, HTTPException, UploadFile

from app.backend.archivos import (
    crear_evaluacion,
    guardar_entrada,
    guardar_resultados_rgb,
    leer_imagen_subida,
)
from app.backend.rgb import analizar_rgb

from app.backend.archivos import guardar_resultados_uv
from app.backend.uv import analizar_uv

import re

from fastapi.responses import FileResponse

from app.backend.config import (
    DATABASE_PATH,
    RESULTS_DIR,
    RGB_MODEL_PATH,
    UV_WOUND_MODEL_PATH,
    UV_COLOR_MODEL_PATH,
    crear_carpetas_datos,
)




@asynccontextmanager
async def lifespan(app: FastAPI):
    crear_carpetas_datos()
    inicializar_base_datos()

    print("Base de datos inicializada.")
    print("Cargando modelos de HeridasApp...")
    app.state.modelos = cargar_todos_los_modelos()
    print(f"Modelos cargados en: {DEVICE}")

    yield

    app.state.modelos = {}


app = FastAPI(
    title="HeridasApp API",
    version="0.1.0",
    lifespan=lifespan,
)
app.include_router(router_seguridad)
app.include_router(router_administracion)


@app.middleware("http")
async def proteger_cache_clinica(request, call_next):
    respuesta = await call_next(request)
    if request.url.path.startswith("/api/v1/"):
        respuesta.headers["Cache-Control"] = "no-store"
    return respuesta


@app.get("/health")
def health():
    return {
        "estado": "ok",
        "dispositivo": str(DEVICE),
        "modelos_cargados": bool(app.state.modelos),
        "modelo_rgb_disponible": RGB_MODEL_PATH.is_file(),
        "modelo_uv_herida_disponible": UV_WOUND_MODEL_PATH.is_file(),
        "modelo_uv_colores_disponible": UV_COLOR_MODEL_PATH.is_file(),
        "base_datos_disponible": DATABASE_PATH.is_file(),
    }

def obtener_personal_clinico(usuario: dict = Depends(obtener_usuario_actual)):
    if usuario["rol"] not in ("medico", "enfermero"):
        raise HTTPException(403, "Tu rol no tiene acceso a esta operación.")
    return usuario


def comprobar_herida_institucion(herida_id: int, institucion_id: int):
    with closing(obtener_conexion()) as conexion:
        fila = conexion.execute(
            """
            SELECT 1
            FROM heridas AS h
            JOIN pacientes AS p ON p.id = h.paciente_id
            WHERE h.id = ? AND p.institucion_id = ?
            """,
            (herida_id, institucion_id),
        ).fetchone()

    if fila is None:
        raise HTTPException(404, "Herida no encontrada.")


def comprobar_evaluacion_institucion(id_evaluacion: str, institucion_id: int):
    with closing(obtener_conexion()) as conexion:
        fila = conexion.execute(
            """
            SELECT 1
            FROM evaluaciones AS e
            JOIN heridas AS h ON h.id = e.herida_id
            JOIN pacientes AS p ON p.id = h.paciente_id
            WHERE e.id = ? AND p.institucion_id = ?
            """,
            (id_evaluacion, institucion_id),
        ).fetchone()

    if fila is None:
        raise HTTPException(404, "Evaluación no encontrada.")

@app.post("/api/v1/analisis/rgb")
async def analizar_imagen_rgb(
    imagen: UploadFile = File(...),
    lado_marcador_cm: float = Form(2.0),
    herida_id: int = Form(...),
    usuario: dict = Depends(obtener_personal_clinico),
):
    if not math.isfinite(lado_marcador_cm) or lado_marcador_cm <= 0:
        raise HTTPException(
            status_code=400,
            detail="El lado del marcador debe ser mayor que cero.",
        )

    comprobar_herida_institucion(herida_id, usuario["institucion_id"])

        

    foto_pil, contenido, extension = await leer_imagen_subida(imagen)

    identificador, carpeta_resultado = crear_evaluacion()

    ruta_entrada = guardar_entrada(
        identificador,
        contenido,
        extension,
    )

    mascara, overlay, medidas = await run_in_threadpool(
        analizar_rgb,
        foto_pil,
        app.state.modelos["rgb"],
        lado_marcador_cm,
    )
    medidas.update(trazabilidad_rgb(app.state.modelos))

    rutas = guardar_resultados_rgb(
        carpeta_resultado,
        mascara,
        overlay,
        medidas,
    )

    registrar_evaluacion(
        id_evaluacion=identificador,
        herida_id=herida_id,
        tipo_analisis="rgb",
        ruta_entrada=str(ruta_entrada),
        carpeta_resultados=str(carpeta_resultado),
        metricas=medidas,
    )

    return {
    "id_evaluacion": identificador,
    "tipo_analisis": "rgb",
    "herida_id": herida_id,
    "medidas": medidas,
    "archivos": {
        "foto_entrada": str(ruta_entrada),
        **rutas,
    },
    "recursos": {
        "mascara": (
            f"/api/v1/evaluaciones/{identificador}"
            "/archivo/mascara_herida.png"
        ),
        "visualizacion": (
            f"/api/v1/evaluaciones/{identificador}"
            "/archivo/resultado_rgb.png"
        ),
        "medidas": (
            f"/api/v1/evaluaciones/{identificador}"
            "/archivo/medidas.json"
        ),
    },
    "nota": (
        "Resultado de segmentación para prototipo. "
        "La medición en cm requiere detectar el ArUco ID 0."
    ),
}


@app.post("/api/v1/analisis/uv")
async def analizar_imagen_uv(
    imagen: UploadFile = File(...),
    herida_id: int = Form(...),
    usuario: dict = Depends(obtener_personal_clinico),
):
    comprobar_herida_institucion(herida_id, usuario["institucion_id"])


    foto_pil, contenido, extension = await leer_imagen_subida(imagen)

    identificador, carpeta_resultado = crear_evaluacion()

    ruta_entrada = guardar_entrada(
        identificador,
        contenido,
        extension,
    )

    try:
        mascara_herida, clases, overlay, porcentajes = await run_in_threadpool(
            analizar_uv,
            foto_pil,
            app.state.modelos["uv_herida"],
            app.state.modelos["uv_colores"],
        )
    except ValueError as error:
        raise HTTPException(
            status_code=422,
            detail=str(error),
        ) from error

    porcentajes.update(trazabilidad_uv(app.state.modelos))
    rutas = guardar_resultados_uv(
        carpeta_resultado,
        mascara_herida,
        clases,
        overlay,
        porcentajes,
    )

    registrar_evaluacion(
        id_evaluacion=identificador,
        herida_id=herida_id,
        tipo_analisis="uv",
        ruta_entrada=str(ruta_entrada),
        carpeta_resultados=str(carpeta_resultado),
        metricas=porcentajes,
    )

    return {
    "id_evaluacion": identificador,
    "tipo_analisis": "uv",
    "porcentajes": porcentajes,
    "herida_id": herida_id,
    "archivos": {
        "foto_entrada": str(ruta_entrada),
        **rutas,
    },
    "recursos": {
        "mascara_herida": (
            f"/api/v1/evaluaciones/{identificador}"
            "/archivo/mascara_herida_uv.png"
        ),
        "mascara_colores": (
            f"/api/v1/evaluaciones/{identificador}"
            "/archivo/mascara_colores_uv.png"
        ),
        "visualizacion": (
            f"/api/v1/evaluaciones/{identificador}"
            "/archivo/resultado_uv.png"
        ),
        "porcentajes": (
            f"/api/v1/evaluaciones/{identificador}"
            "/archivo/porcentajes_uv.json"
        ),
    },
}


ARCHIVOS_RESULTADO_PERMITIDOS = {
    "mascara_herida.png",
    "resultado_rgb.png",
    "medidas.json",
    "mascara_herida_uv.png",
    "mascara_colores_uv.png",
    "resultado_uv.png",
    "porcentajes_uv.json",
}


@app.get("/api/v1/evaluaciones/{id_evaluacion}/archivo/{nombre_archivo}")
def obtener_archivo_resultado(
    id_evaluacion: str,
    nombre_archivo: str,
    usuario: dict = Depends(obtener_personal_clinico),
):
    if not re.fullmatch(r"[a-f0-9]{32}", id_evaluacion):
        raise HTTPException(
            status_code=404,
            detail="Evaluación no encontrada.",
        )

    if nombre_archivo != "original" and nombre_archivo not in ARCHIVOS_RESULTADO_PERMITIDOS:
        raise HTTPException(
            status_code=404,
            detail="Archivo no disponible.",
        )

    comprobar_evaluacion_institucion(id_evaluacion, usuario["institucion_id"])
    if nombre_archivo == "original":
        candidatos = (INPUT_DIR / f"{id_evaluacion}.{extension}" for extension in ("jpg", "png"))
        ruta = next((candidato for candidato in candidatos if candidato.is_file()), None)
    else:
        ruta = RESULTS_DIR / id_evaluacion / nombre_archivo

    if ruta is None or not ruta.is_file():
        raise HTTPException(
            status_code=404,
            detail="El archivo no existe.",
        )

    return FileResponse(ruta)



def comprobar_paciente_institucion(paciente_id: int, institucion_id: int):
    with closing(obtener_conexion()) as conexion:
        fila = conexion.execute(
            "SELECT 1 FROM pacientes WHERE id = ? AND institucion_id = ?",
            (paciente_id, institucion_id),
        ).fetchone()

    if fila is None:
        raise HTTPException(404, "Paciente no encontrado.")


@app.post("/api/v1/pacientes", status_code=201)
def registrar_paciente(
    datos: PacienteCrear,
    usuario: dict = Depends(obtener_personal_clinico),
):
    try:
        return crear_paciente(
            codigo=datos.codigo,
            nombre=datos.nombre,
            institucion_id=usuario["institucion_id"],
            documento=datos.documento,
            fecha_nacimiento=datos.fecha_nacimiento.isoformat() if datos.fecha_nacimiento else None,
            genero=datos.genero,
            telefono=datos.telefono,
        )
    except sqlite3.IntegrityError as error:
        raise HTTPException(409, "Ese código de paciente no está disponible.") from error


@app.get("/api/v1/pacientes")
def obtener_pacientes(usuario: dict = Depends(obtener_usuario_actual)):
    if usuario["rol"] not in ("medico", "enfermero"):
        raise HTTPException(403, "Tu rol no tiene acceso a la lista de pacientes.")

    with closing(obtener_conexion()) as conexion:
        filas = conexion.execute(
            """
            SELECT id, codigo, nombre, fecha_creacion, documento, fecha_nacimiento, genero, telefono
            FROM pacientes
            WHERE institucion_id = ?
            ORDER BY id DESC
            """,
            (usuario["institucion_id"],),
        ).fetchall()

    return [dict(fila) for fila in filas]


@app.put("/api/v1/pacientes/{paciente_id}")
def editar_paciente(
    paciente_id: int,
    datos: PacienteCrear,
    usuario: dict = Depends(obtener_personal_clinico),
):
    try:
        with closing(obtener_conexion()) as conexion, conexion:
            cursor = conexion.execute(
                """
                UPDATE pacientes
                SET nombre = ?, documento = ?, fecha_nacimiento = ?, genero = ?, telefono = ?
                WHERE id = ? AND institucion_id = ?
                """,
                (
                    datos.nombre, datos.documento,
                    datos.fecha_nacimiento.isoformat() if datos.fecha_nacimiento else None,
                    datos.genero, datos.telefono, paciente_id, usuario["institucion_id"],
                ),
            )
            if cursor.rowcount == 0:
                raise HTTPException(404, "Paciente no encontrado.")
            return dict(conexion.execute(
                """
                SELECT id, codigo, nombre, fecha_creacion, documento, fecha_nacimiento, genero, telefono
                FROM pacientes WHERE id = ?
                """,
                (paciente_id,),
            ).fetchone())
    except sqlite3.IntegrityError as error:
        raise HTTPException(409, "Ese código de paciente no está disponible.") from error


@app.post("/api/v1/pacientes/{paciente_id}/heridas", status_code=201)
def registrar_herida(
    paciente_id: int,
    datos: HeridaCrear,
    usuario: dict = Depends(obtener_personal_clinico),
):
    comprobar_paciente_institucion(paciente_id, usuario["institucion_id"])
    return crear_herida(
        paciente_id=paciente_id,
        ubicacion=datos.ubicacion,
        notas=datos.notas,
        estado=datos.estado,
        fecha_registro=datos.fecha_registro.isoformat(),
    )


@app.get("/api/v1/pacientes/{paciente_id}/heridas")
def obtener_heridas_paciente(
    paciente_id: int,
    usuario: dict = Depends(obtener_personal_clinico),
):
    comprobar_paciente_institucion(paciente_id, usuario["institucion_id"])
    return listar_heridas_paciente(paciente_id)

@app.get("/api/v1/heridas/{herida_id}/evaluaciones")
def obtener_evaluaciones_herida(
    herida_id: int,
    usuario: dict = Depends(obtener_personal_clinico),
):
    comprobar_herida_institucion(herida_id, usuario["institucion_id"])
    return listar_evaluaciones_herida(herida_id)



def trazabilidad_rgb(modelos):
    from app.backend.config import RGB_MODEL_PATH

    return {
        "modelo_version": RGB_MODEL_PATH.stem,
        "dataset_version": "FUSeg (split local del entrenamiento V2)",
        "umbral_herida": float(modelos["rgb"]["umbral"]),
    }


def trazabilidad_uv(modelos):
    from app.backend.config import UV_COLOR_MODEL_PATH, UV_WOUND_MODEL_PATH

    return {
        "modelo_herida_version": f"{UV_WOUND_MODEL_PATH.parent.name}/{UV_WOUND_MODEL_PATH.stem}",
        "modelo_colores_version": f"{UV_COLOR_MODEL_PATH.parent.name}/{UV_COLOR_MODEL_PATH.stem}",
        "dataset_version": "HeridasApp_Dataset_UV_Hibrido_v1",
        "umbral_herida": float(modelos["uv_herida"]["umbral"]),
        "regla_colores": "argmax entre otros, rojo y cian",
    }


def buscar_solicitud_clinica(id_clinico, herida_id, profesional_id):
    with closing(obtener_conexion()) as conexion:
        fila = conexion.execute(
            """
            SELECT id, herida_id, profesional_id, fecha_creacion, observaciones,
                   analisis_rgb_id, analisis_uv_id
            FROM evaluaciones_clinicas WHERE id = ?
            """,
            (id_clinico,),
        ).fetchone()
    if fila is not None:
        if (fila["herida_id"], fila["profesional_id"]) != (herida_id, profesional_id):
            raise HTTPException(409, "La solicitud de guardado ya fue utilizada.")
        return dict(fila)
    return None


def procesar_evaluacion_clinica(
    herida_id,
    profesional_id,
    observaciones,
    lado_marcador_cm,
    archivo_rgb,
    archivo_uv,
    rgb_no_comparable,
    uv_no_comparable,
    id_clinico,
):
    foto_rgb, contenido_rgb, extension_rgb = archivo_rgb
    foto_uv, contenido_uv, extension_uv = archivo_uv
    modelos = app.state.modelos

    mascara_rgb, overlay_rgb, medidas = analizar_rgb(
        foto_rgb, modelos["rgb"], lado_marcador_cm
    )

    try:
        mascara_uv, clases, overlay_uv, porcentajes = analizar_uv(
            foto_uv, modelos["uv_herida"], modelos["uv_colores"]
        )
    except ValueError as error:
        raise HTTPException(422, f"No se pudo analizar la foto UV. {error}") from error

    medidas.update(trazabilidad_rgb(modelos))
    porcentajes.update(trazabilidad_uv(modelos))
    
    if rgb_no_comparable is not None:
        medidas["no_comparable"] = rgb_no_comparable

    if uv_no_comparable is not None:
        porcentajes["no_comparable"] = uv_no_comparable

    carpetas_creadas = []
    entradas_creadas = []

    try:
        rgb_id, carpeta_rgb = crear_evaluacion()
        carpetas_creadas.append(carpeta_rgb)

        uv_id, carpeta_uv = crear_evaluacion()
        carpetas_creadas.append(carpeta_uv)

        entradas_creadas.append(INPUT_DIR / f"{rgb_id}{extension_rgb}")
        entrada_rgb = guardar_entrada(rgb_id, contenido_rgb, extension_rgb)

        entradas_creadas.append(INPUT_DIR / f"{uv_id}{extension_uv}")
        entrada_uv = guardar_entrada(uv_id, contenido_uv, extension_uv)

        guardar_resultados_rgb(carpeta_rgb, mascara_rgb, overlay_rgb, medidas)
        guardar_resultados_uv(carpeta_uv, mascara_uv, clases, overlay_uv, porcentajes)

        return guardar_evaluacion_clinica(
            id_clinico=id_clinico,
            herida_id=herida_id,
            profesional_id=profesional_id,
            observaciones=observaciones,
            rgb={
                "id": rgb_id,
                "entrada": entrada_rgb,
                "carpeta": carpeta_rgb,
                "metricas": medidas,
            },
            uv={
                "id": uv_id,
                "entrada": entrada_uv,
                "carpeta": carpeta_uv,
                "metricas": porcentajes,
            },
        )
    except Exception as error:
        for ruta in entradas_creadas:
            ruta.unlink(missing_ok=True)
        for carpeta in carpetas_creadas:
            rmtree(carpeta, ignore_errors=True)
        if isinstance(error, sqlite3.IntegrityError):
            existente = buscar_solicitud_clinica(id_clinico, herida_id, profesional_id)
            if existente is not None:
                return existente
        raise


@app.post("/api/v1/heridas/{herida_id}/evaluaciones-clinicas", status_code=201)
async def crear_evaluacion_clinica(
    herida_id: int,
    imagen_rgb: UploadFile = File(...),
    imagen_uv: UploadFile = File(...),
    observaciones: str = Form("", max_length=500),
    lado_marcador_cm: float = Form(2.0),
    rgb_no_comparable: bool | None = Form(None),
    uv_no_comparable: bool | None = Form(None),
    solicitud_id: UUID | None = Form(None),
    usuario: dict = Depends(obtener_personal_clinico),
):
    comprobar_herida_institucion(herida_id, usuario["institucion_id"])
    id_clinico = solicitud_id.hex if solicitud_id else uuid4().hex
    existente = buscar_solicitud_clinica(id_clinico, herida_id, usuario["id"])
    if existente is not None:
        return existente

    if not math.isfinite(lado_marcador_cm) or lado_marcador_cm <= 0:
        raise HTTPException(400, "El lado del marcador debe ser un número mayor que cero.")

    archivo_rgb = await leer_imagen_subida(imagen_rgb)
    archivo_uv = await leer_imagen_subida(imagen_uv)

    return await run_in_threadpool(
        procesar_evaluacion_clinica,
        herida_id,
        usuario["id"],
        observaciones.strip() or None,
        lado_marcador_cm,
        archivo_rgb,
        archivo_uv,
        rgb_no_comparable,
        uv_no_comparable,
        id_clinico,
    )

@app.get("/api/v1/heridas/{herida_id}/historial")
def obtener_historial_clinico(
    herida_id: int,
    usuario: dict = Depends(obtener_personal_clinico),
):
    comprobar_herida_institucion(herida_id, usuario["institucion_id"])
    return listar_historial_clinico(herida_id)
