import cv2
import numpy as np
import torch
from PIL import Image, ImageOps

from app.backend.modelos import DEVICE


MEAN = np.array([0.485, 0.456, 0.406], dtype=np.float32)
STD = np.array([0.229, 0.224, 0.225], dtype=np.float32)


def letterbox_pil(imagen, size):
    ancho, alto = imagen.size
    factor = size / max(ancho, alto)

    nuevo_ancho = max(1, round(ancho * factor))
    nuevo_alto = max(1, round(alto * factor))

    reducida = imagen.resize(
        (nuevo_ancho, nuevo_alto),
        Image.Resampling.BILINEAR,
    )

    izquierda = (size - nuevo_ancho) // 2
    arriba = (size - nuevo_alto) // 2

    fondo = Image.new("RGB", (size, size), (0, 0, 0))
    fondo.paste(reducida, (izquierda, arriba))

    return fondo, (izquierda, arriba, nuevo_ancho, nuevo_alto)


@torch.inference_mode()
def segmentar_herida_rgb(foto_pil, datos_modelo):
    foto_pil = ImageOps.exif_transpose(foto_pil).convert("RGB")

    ancho_original, alto_original = foto_pil.size
    tamano = datos_modelo["tamano_entrada"]
    umbral = datos_modelo["umbral"]
    modelo = datos_modelo["modelo"]

    entrada, (izquierda, arriba, nuevo_ancho, nuevo_alto) = (
        letterbox_pil(foto_pil, tamano)
    )

    arreglo = np.asarray(entrada, dtype=np.float32) / 255.0
    arreglo = (arreglo - MEAN) / STD

    tensor = torch.from_numpy(
        np.ascontiguousarray(arreglo.transpose(2, 0, 1))
    ).unsqueeze(0).to(DEVICE)

    probabilidades = torch.sigmoid(modelo(tensor))[0, 0].cpu().numpy()

    region = probabilidades[
        arriba:arriba + nuevo_alto,
        izquierda:izquierda + nuevo_ancho,
    ]

    probabilidades_originales = cv2.resize(
        region,
        (ancho_original, alto_original),
        interpolation=cv2.INTER_LINEAR,
    )

    mascara = (probabilidades_originales >= umbral).astype(np.uint8)

    numero, etiquetas, estadisticas, _ = cv2.connectedComponentsWithStats(
        mascara,
        connectivity=8,
    )

    mascara_limpia = np.zeros_like(mascara)
    area_minima = max(12, int(mascara.size * 0.0001))

    for componente in range(1, numero):
        area = estadisticas[componente, cv2.CC_STAT_AREA]

        if area >= area_minima:
            mascara_limpia[etiquetas == componente] = 1

    return np.asarray(foto_pil), mascara_limpia


def detectar_pixeles_por_cm(rgb, lado_marcador_cm):
    diccionario = cv2.aruco.getPredefinedDictionary(
        cv2.aruco.DICT_4X4_50
    )

    detector = cv2.aruco.ArucoDetector(diccionario)

    esquinas, ids, _ = detector.detectMarkers(
        cv2.cvtColor(rgb, cv2.COLOR_RGB2GRAY)
    )

    if ids is None:
        return None, None

    candidatos = np.flatnonzero(ids.flatten() == 0)

    if not len(candidatos):
        return None, None

    vertices = esquinas[int(candidatos[0])].reshape(4, 2)

    lados_pixeles = np.linalg.norm(
        vertices - np.roll(vertices, -1, axis=0),
        axis=1,
    )

    pixeles_por_cm = float(lados_pixeles.mean() / lado_marcador_cm)

    return pixeles_por_cm, vertices


def medir_herida(rgb, mascara, lado_marcador_cm):
    mascara_medicion = mascara.copy().astype(np.uint8)

    pixeles_por_cm, vertices = detectar_pixeles_por_cm(
        rgb,
        lado_marcador_cm,
    )

    if vertices is not None:
        cv2.fillConvexPoly(
            mascara_medicion,
            vertices.astype(np.int32),
            0,
        )

    area_pixeles = int(mascara_medicion.sum())
    ys, xs = np.where(mascara_medicion > 0)

    largo_pixeles = 0.0
    ancho_pixeles = 0.0

    if len(xs) >= 3:
        _, dimensiones, _ = cv2.minAreaRect(
            np.column_stack([xs, ys]).astype(np.float32)
        )

        largo_pixeles, ancho_pixeles = sorted(
            [float(dimensiones[0]), float(dimensiones[1])],
            reverse=True,
        )

    if pixeles_por_cm is None:
        area_cm2 = None
        largo_cm = None
        ancho_cm = None
    else:
        area_cm2 = round(area_pixeles / pixeles_por_cm**2, 3)
        largo_cm = round(largo_pixeles / pixeles_por_cm, 3)
        ancho_cm = round(ancho_pixeles / pixeles_por_cm, 3)

    medidas = {
        "marcador_detectado": pixeles_por_cm is not None,
        "lado_marcador_cm": lado_marcador_cm,
        "pixeles_por_cm": (
            round(pixeles_por_cm, 4)
            if pixeles_por_cm is not None
            else None
        ),
        "area_pixeles": area_pixeles,
        "largo_pixeles": round(largo_pixeles, 2),
        "ancho_pixeles": round(ancho_pixeles, 2),
        "area_cm2": area_cm2,
        "largo_cm": largo_cm,
        "ancho_cm": ancho_cm,
    }

    return medidas, mascara_medicion


def crear_overlay(rgb, mascara):
    visualizacion = rgb.copy()
    zona_herida = mascara.astype(bool)

    visualizacion[zona_herida] = (
        0.65 * visualizacion[zona_herida]
        + 0.35 * np.array([0, 255, 0])
    ).astype(np.uint8)

    return visualizacion


def analizar_rgb(foto_pil, datos_modelo, lado_marcador_cm):
    rgb, mascara = segmentar_herida_rgb(foto_pil, datos_modelo)

    medidas, mascara_medicion = medir_herida(
        rgb,
        mascara,
        lado_marcador_cm,
    )

    overlay = crear_overlay(rgb, mascara_medicion)

    return mascara_medicion, overlay, medidas