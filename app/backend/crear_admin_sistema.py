"""Crea la primera cuenta de administración desde una terminal local."""

from contextlib import closing
from getpass import getpass

from app.backend.database import inicializar_base_datos, obtener_conexion
from app.backend.seguridad import hash_contrasenas


def main():
    correo = input("Correo del administrador: ").strip().lower()
    nombre = input("Nombre del administrador: ").strip()
    contrasena = getpass("Contraseña nueva (12 a 128 caracteres): ")
    if "@" not in correo or not nombre or not 12 <= len(contrasena) <= 128:
        raise SystemExit("Datos inválidos.")
    if contrasena != getpass("Confirma la contraseña: "):
        raise SystemExit("Las contraseñas no coinciden.")

    inicializar_base_datos()
    with closing(obtener_conexion()) as conexion, conexion:
        conexion.execute("BEGIN IMMEDIATE")
        if conexion.execute("SELECT 1 FROM usuarios WHERE rol = 'admin_sistema'").fetchone():
            raise SystemExit("Ya existe una cuenta de administración del sistema.")
        if conexion.execute("SELECT 1 FROM usuarios WHERE correo = ?", (correo,)).fetchone():
            raise SystemExit("Ese correo ya está registrado.")
        conexion.execute(
            """
            INSERT INTO usuarios (correo, nombre, contrasena_hash, rol)
            VALUES (?, ?, ?, 'admin_sistema')
            """,
            (correo, nombre, hash_contrasenas.hash(contrasena)),
        )
    print("Administrador del sistema creado.")


if __name__ == "__main__":
    main()
