import numpy as np
import torch
from PIL import Image, ImageOps
from torchvision.transforms import functional as TF

from app.backend.modelos import DEVICE


MEAN = [0.485, 0.456, 0.406]
STD = [0.229, 0.224, 0.225]


def preparar_imagen(imagen, tamano):
    ancho, alto = imagen.size
    escala = min(tamano / ancho, tamano / alto)

    nuevo_ancho = round(ancho * escala)
    nuevo_alto = round(alto * escala)

    izquierda = (tamano - nuevo_ancho) // 2
    arriba = (tamano - nuevo_alto) // 2

    lienzo = Image.new("RGB", (tamano, tamano), (124, 116, 104))

    lienzo.paste(
        imagen.resize(
            (nuevo_ancho, nuevo_alto),
            Image.Resampling.BILINEAR,
        ),
        (izquierda, arriba),
    )

    tensor = TF.normalize(
        TF.to_tensor(lienzo),
        MEAN,
        STD,
    )[None].to(DEVICE)

    return tensor, (izquierda, arriba, nuevo_ancho, nuevo_alto)


def caja_herida(mascara):
    ys, xs = np.where(mascara > 127)

    if len(xs) == 0:
        raise ValueError("La U-Net no encontró una herida UV.")

    alto, ancho = mascara.shape

    lado = max(
        int(xs.max() - xs.min() + 1),
        int(ys.max() - ys.min() + 1),
    )

    margen = max(8, round(lado * 0.15))

    return (
        max(0, int(xs.min()) - margen),
        max(0, int(ys.min()) - margen),
        min(ancho, int(xs.max()) + margen + 1),
        min(alto, int(ys.max()) + margen + 1),
    )


@torch.inference_mode()
def analizar_uv(foto_pil, datos_herida, datos_colores):
    imagen = ImageOps.exif_transpose(foto_pil).convert("RGB")
    ancho, alto = imagen.size

    # 1. Segmentación de la herida UV
    tensor_herida, (izquierda, arriba, nuevo_ancho, nuevo_alto) = (
        preparar_imagen(imagen, datos_herida["tamano_entrada"])
    )

    probabilidades_herida = torch.sigmoid(
        datos_herida["modelo"](tensor_herida)
    )[0, 0].cpu().numpy()

    region = probabilidades_herida[
        arriba:arriba + nuevo_alto,
        izquierda:izquierda + nuevo_ancho,
    ]

    probabilidad_original = np.asarray(
        Image.fromarray(region.astype("float32")).resize(
            (ancho, alto),
            Image.Resampling.BILINEAR,
        )
    )

    mascara_herida = (
        probabilidad_original >= datos_herida["umbral"]
    ).astype(np.uint8)

    pixeles_herida = int(mascara_herida.sum())

    if pixeles_herida == 0:
        raise ValueError("La U-Net no encontró una herida UV.")

    # 2. Recorte alrededor de la herida y clasificación de colores
    x0, y0, x1, y1 = caja_herida(mascara_herida * 255)

    recorte = imagen.crop((x0, y0, x1, y1)).resize(
        (
            datos_colores["tamano_entrada"],
            datos_colores["tamano_entrada"],
        ),
        Image.Resampling.BILINEAR,
    )

    tensor_colores = TF.normalize(
        TF.to_tensor(recorte),
        MEAN,
        STD,
    )[None].to(DEVICE)

    probabilidades_colores = torch.softmax(
        datos_colores["modelo"](tensor_colores),
        dim=1,
    )[0].cpu().numpy()

    probabilidades_originales = np.zeros(
        (3, alto, ancho),
        dtype=np.float32,
    )

    for clase in range(3):
        probabilidades_originales[clase, y0:y1, x0:x1] = np.asarray(
            Image.fromarray(probabilidades_colores[clase]).resize(
                (x1 - x0, y1 - y0),
                Image.Resampling.BILINEAR,
            )
        )

    clases = probabilidades_originales.argmax(axis=0).astype(np.uint8)
    clases[mascara_herida == 0] = 255

    pixeles_rojos = int((clases == 1).sum())
    pixeles_cian = int((clases == 2).sum())
    pixeles_otros = int((clases == 0).sum())

    # 3. Visualización de los colores detectados
    visualizacion = np.asarray(imagen).copy()

    paleta = {
        1: np.array([255, 40, 70], dtype=np.uint8),
        2: np.array([20, 220, 240], dtype=np.uint8),
    }

    for clase, color in paleta.items():
        zona = clases == clase

        visualizacion[zona] = (
            0.45 * visualizacion[zona] + 0.55 * color
        ).astype(np.uint8)

    porcentajes = {
        "pixeles_herida": pixeles_herida,
        "pixeles_rojos": pixeles_rojos,
        "pixeles_cian": pixeles_cian,
        "pixeles_otros": pixeles_otros,
        "porcentaje_rojo": round(
            100 * pixeles_rojos / pixeles_herida,
            2,
        ),
        "porcentaje_cian": round(
            100 * pixeles_cian / pixeles_herida,
            2,
        ),
        "porcentaje_otros": round(
            100 * pixeles_otros / pixeles_herida,
            2,
        ),
        "umbral_herida": datos_herida["umbral"],
        "estado": (
            "Porcentajes experimentales de imagen; "
            "las etiquetas UV aún requieren validación clínica."
        ),
    }

    return mascara_herida, clases, visualizacion, porcentajes