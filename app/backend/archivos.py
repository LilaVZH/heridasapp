import io
import json
from pathlib import Path
from uuid import uuid4

import numpy as np
from fastapi import HTTPException, UploadFile
from PIL import Image, ImageOps

from app.backend.config import INPUT_DIR, RESULTS_DIR


MAX_FILE_SIZE = 20 * 1024 * 1024  # 20 MB


async def leer_imagen_subida(archivo: UploadFile):
    contenido = await archivo.read(MAX_FILE_SIZE + 1)

    if not contenido:
        raise HTTPException(
            status_code=400,
            detail="No se recibió ninguna imagen.",
        )

    if len(contenido) > MAX_FILE_SIZE:
        raise HTTPException(
            status_code=413,
            detail="La imagen supera el límite de 20 MB.",
        )

    try:
        with Image.open(io.BytesIO(contenido)) as imagen_original:
            formato = imagen_original.format
            if formato not in {"JPEG", "PNG"}:
                raise ValueError("Formato de imagen no admitido.")
            if imagen_original.width * imagen_original.height > 20_000_000:
                raise ValueError("La resolución supera 20 megapíxeles.")
            imagen = ImageOps.exif_transpose(imagen_original).convert("RGB")
    except Exception as error:
        raise HTTPException(
            status_code=400,
            detail="Usa una imagen JPEG o PNG válida de hasta 20 megapíxeles.",
        ) from error

    extension = ".png" if formato.upper() == "PNG" else ".jpg"

    return imagen, contenido, extension


def crear_evaluacion():
    identificador = uuid4().hex
    carpeta_resultado = RESULTS_DIR / identificador
    carpeta_resultado.mkdir(parents=True, exist_ok=False)

    return identificador, carpeta_resultado


def guardar_entrada(identificador, contenido, extension):
    ruta = INPUT_DIR / f"{identificador}{extension}"
    ruta.write_bytes(contenido)
    return ruta


def guardar_resultados_rgb(carpeta, mascara, overlay, medidas):
    ruta_mascara = carpeta / "mascara_herida.png"
    ruta_overlay = carpeta / "resultado_rgb.png"
    ruta_medidas = carpeta / "medidas.json"

    Image.fromarray((mascara * 255).astype(np.uint8)).save(ruta_mascara)
    Image.fromarray(overlay).save(ruta_overlay)

    with ruta_medidas.open("w", encoding="utf-8") as archivo:
        json.dump(medidas, archivo, ensure_ascii=False, indent=2)

    return {
        "mascara": str(ruta_mascara),
        "visualizacion": str(ruta_overlay),
        "medidas": str(ruta_medidas),
    }

def guardar_resultados_uv(
    carpeta,
    mascara_herida,
    clases_colores,
    overlay,
    porcentajes,
):
    ruta_mascara_herida = carpeta / "mascara_herida_uv.png"
    ruta_mascara_colores = carpeta / "mascara_colores_uv.png"
    ruta_overlay = carpeta / "resultado_uv.png"
    ruta_porcentajes = carpeta / "porcentajes_uv.json"

    Image.fromarray(
        (mascara_herida * 255).astype(np.uint8)
    ).save(ruta_mascara_herida)

    Image.fromarray(clases_colores).save(ruta_mascara_colores)

    Image.fromarray(overlay).save(ruta_overlay)

    with ruta_porcentajes.open("w", encoding="utf-8") as archivo:
        json.dump(
            porcentajes,
            archivo,
            ensure_ascii=False,
            indent=2,
        )

    return {
        "mascara_herida": str(ruta_mascara_herida),
        "mascara_colores": str(ruta_mascara_colores),
        "visualizacion": str(ruta_overlay),
        "porcentajes": str(ruta_porcentajes),
    }
