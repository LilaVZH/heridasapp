import torch
import segmentation_models_pytorch as smp

from app.backend.arquitecturas_uv import UNetResNet18
from app.backend.config import (
    RGB_MODEL_PATH,
    UV_WOUND_MODEL_PATH,
    UV_COLOR_MODEL_PATH,
)


DEVICE = torch.device("cuda" if torch.cuda.is_available() else "cpu")


def cargar_modelo_rgb():
    checkpoint = torch.load(
        RGB_MODEL_PATH,
        map_location="cpu",
        weights_only=True,
    )

    modelo = smp.Unet(
        encoder_name="resnet18",
        encoder_weights=None,
        in_channels=3,
        classes=1,
        activation=None,
    )

    modelo.load_state_dict(checkpoint["state_dict"])
    modelo.to(DEVICE)
    modelo.eval()

    return {
        "modelo": modelo,
        "tamano_entrada": checkpoint.get("img_size", 256),
        "umbral": checkpoint.get("threshold", 0.5),
        "version": checkpoint.get("version", "v2"),
    }


def cargar_modelo_uv_herida():
    checkpoint = torch.load(
        UV_WOUND_MODEL_PATH,
        map_location="cpu",
        weights_only=True,
    )

    modelo = UNetResNet18(classes=1)
    modelo.load_state_dict(checkpoint["state_dict"])
    modelo.to(DEVICE)
    modelo.eval()

    return {
        "modelo": modelo,
        "tamano_entrada": checkpoint.get("img_size", 320),
        "umbral": 0.65,
        "mejor_dice_validacion": checkpoint.get("best_val_dice"),
    }


def cargar_modelo_uv_colores():
    checkpoint = torch.load(
        UV_COLOR_MODEL_PATH,
        map_location="cpu",
        weights_only=True,
    )

    modelo = UNetResNet18(classes=3)
    modelo.load_state_dict(checkpoint["state_dict"])
    modelo.to(DEVICE)
    modelo.eval()

    return {
        "modelo": modelo,
        "tamano_entrada": checkpoint.get("size", 256),
        "clases": {
            0: "otros",
            1: "rojo",
            2: "cian",
        },
        "dice_rojo_validacion": checkpoint.get("val_dice_rojo"),
        "dice_cian_validacion": checkpoint.get("val_dice_cian"),
    }


def cargar_todos_los_modelos():
    return {
        "rgb": cargar_modelo_rgb(),
        "uv_herida": cargar_modelo_uv_herida(),
        "uv_colores": cargar_modelo_uv_colores(),
    }