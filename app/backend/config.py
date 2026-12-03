import os
from pathlib import Path


# Raíz: C:\Universidad\Heridas_Diabetes
PROJECT_ROOT = Path(__file__).resolve().parents[2]
MODEL_ROOT = Path(os.environ.get("HERIDASAPP_RAIZ_MODELOS", PROJECT_ROOT)).resolve()

# Modelos ya entrenados
RGB_MODEL_PATH = MODEL_ROOT / "modelos" / "unet_fuseg_resnet18_v2.pth"

UV_WOUND_MODEL_PATH = (
    MODEL_ROOT
    / "HeridasApp_Dataset_UV_Hibrido_v1"
    / "resultados_unet_uv_herida"
    / "unet_resnet18_uv_best.pth"
)

UV_COLOR_MODEL_PATH = (
    MODEL_ROOT
    / "HeridasApp_Dataset_UV_Hibrido_v1"
    / "resultados_unet_uv_colores_v2"
    / "unet_uv_colores_best.pth"
)

# Archivos creados por el backend
BACKEND_DATA = Path(
    os.environ.get("HERIDASAPP_DIRECTORIO_DATOS", PROJECT_ROOT / "app" / "backend" / "datos")
).resolve()
INPUT_DIR = BACKEND_DATA / "entradas"
RESULTS_DIR = BACKEND_DATA / "resultados"
DATABASE_PATH = BACKEND_DATA / "heridasapp.db"


def crear_carpetas_datos():
    INPUT_DIR.mkdir(parents=True, exist_ok=True)
    RESULTS_DIR.mkdir(parents=True, exist_ok=True)
