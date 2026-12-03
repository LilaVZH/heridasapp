"""Respaldo y restauración del almacenamiento de HeridasApp."""

import argparse
import shutil
import sqlite3
from contextlib import closing
from pathlib import Path, PurePosixPath
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile

from app.backend.config import DATABASE_PATH, INPUT_DIR, RESULTS_DIR


def comprobar_bd(ruta):
    with closing(sqlite3.connect(ruta.resolve().as_uri() + "?mode=ro", uri=True)) as conexion:
        if conexion.execute("PRAGMA quick_check").fetchone() != ("ok",):
            raise ValueError("SQLite no supera la comprobación de integridad.")
        if conexion.execute("PRAGMA foreign_key_check").fetchone():
            raise ValueError("SQLite contiene referencias inválidas.")
        if not conexion.execute(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'evaluaciones_clinicas'"
        ).fetchone():
            raise ValueError("El archivo no es una base de HeridasApp con el esquema clínico.")


def respaldar(destino):
    destino = destino.resolve()
    if destino.is_relative_to(INPUT_DIR) or destino.is_relative_to(RESULTS_DIR):
        raise ValueError("Guarda el respaldo fuera de entradas y resultados.")
    with TemporaryDirectory() as temporal:
        db = Path(temporal) / "heridasapp.db"
        with closing(sqlite3.connect(DATABASE_PATH.resolve().as_uri() + "?mode=ro", uri=True)) as origen:
            with closing(sqlite3.connect(db)) as copia:
                origen.backup(copia)
        comprobar_bd(db)
        with ZipFile(destino, "x", compression=ZIP_DEFLATED) as archivo:
            archivo.write(db, "heridasapp.db")
            for nombre, carpeta in (("entradas", INPUT_DIR), ("resultados", RESULTS_DIR)):
                for ruta in sorted(carpeta.rglob("*")):
                    if ruta.is_file() and not ruta.is_symlink():
                        archivo.write(ruta, f"{nombre}/{ruta.relative_to(carpeta).as_posix()}")


def restaurar(origen, destino):
    destino = destino.resolve()
    if destino.exists():
        raise FileExistsError("Usa una carpeta nueva para revisar el respaldo restaurado.")

    with TemporaryDirectory() as temporal, ZipFile(origen) as archivo:
        base = Path(temporal)
        vistos = set()
        for item in archivo.infolist():
            nombre = PurePosixPath(item.filename)
            partes = nombre.parts
            permitido = item.filename == "heridasapp.db" or (
                len(partes) >= 2 and partes[0] in {"entradas", "resultados"}
            )
            if (not permitido or nombre.is_absolute() or ".." in partes
                    or any(":" in parte or "\\" in parte for parte in partes)):
                raise ValueError(f"Ruta inesperada en el respaldo: {item.filename}")
            destino_temporal = base.joinpath(*partes)
            if not destino_temporal.resolve().is_relative_to(base.resolve()):
                raise ValueError("Ruta fuera del directorio de restauración.")
            if destino_temporal.resolve() in vistos or item.is_dir():
                raise ValueError("El respaldo contiene una entrada duplicada o inválida.")
            vistos.add(destino_temporal.resolve())
            destino_temporal.parent.mkdir(parents=True, exist_ok=True)
            with archivo.open(item) as entrada, destino_temporal.open("xb") as salida:
                shutil.copyfileobj(entrada, salida)
        comprobar_bd(base / "heridasapp.db")
        shutil.copytree(base, destino)
        for nombre in ("entradas", "resultados"):
            (destino / nombre).mkdir(exist_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="accion", required=True)
    backup = sub.add_parser("respaldar", help="Detén Uvicorn antes de copiar los archivos.")
    backup.add_argument("archivo_zip", type=Path)
    restore = sub.add_parser("restaurar")
    restore.add_argument("archivo_zip", type=Path)
    restore.add_argument("carpeta_nueva", type=Path)
    args = parser.parse_args()
    if args.accion == "respaldar":
        respaldar(args.archivo_zip)
        print(f"Respaldo verificado: {args.archivo_zip}")
    else:
        restaurar(args.archivo_zip, args.carpeta_nueva)
        print(f"Restauración verificada: {args.carpeta_nueva}")


if __name__ == "__main__":
    main()
