import sqlite3
import json

from app.backend.config import DATABASE_PATH
from contextlib import closing


def obtener_conexion():
    conexion = sqlite3.connect(DATABASE_PATH)

    conexion.row_factory = sqlite3.Row
    conexion.execute("PRAGMA foreign_keys = ON")

    return conexion


def inicializar_base_datos():
    DATABASE_PATH.parent.mkdir(parents=True, exist_ok=True)

    with closing(obtener_conexion()) as conexion, conexion:
        conexion.executescript(
            """
            CREATE TABLE IF NOT EXISTS instituciones (
                id INTEGER PRIMARY KEY,
                nombre TEXT NOT NULL,
                activa INTEGER NOT NULL DEFAULT 1 CHECK (activa IN (0, 1))
            );

            CREATE TABLE IF NOT EXISTS usuarios (
                id INTEGER PRIMARY KEY,
                institucion_id INTEGER REFERENCES instituciones(id),
                correo TEXT NOT NULL COLLATE NOCASE UNIQUE,
                nombre TEXT NOT NULL,
                contrasena_hash TEXT NOT NULL,
                rol TEXT NOT NULL CHECK (
                    rol IN ('admin_sistema', 'admin_institucion', 'medico', 'enfermero')
                ),
                activo INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0, 1)),
                CHECK (
                    (rol = 'admin_sistema' AND institucion_id IS NULL)
                    OR (rol <> 'admin_sistema' AND institucion_id IS NOT NULL)
                )
            );

            
            CREATE TABLE IF NOT EXISTS pacientes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                codigo TEXT NOT NULL UNIQUE,
                nombre TEXT,
                fecha_creacion TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
            );

            CREATE TABLE IF NOT EXISTS heridas (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                paciente_id INTEGER NOT NULL,
                ubicacion TEXT,
                notas TEXT,
                estado TEXT NOT NULL DEFAULT 'activa',
                fecha_creacion TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,

                FOREIGN KEY (paciente_id)
                    REFERENCES pacientes(id)
                    ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS evaluaciones (
                id TEXT PRIMARY KEY,
                herida_id INTEGER,
                tipo_analisis TEXT NOT NULL,
                fecha_creacion TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,

                ruta_entrada TEXT NOT NULL,
                carpeta_resultados TEXT NOT NULL,
                metricas_json TEXT NOT NULL,

                FOREIGN KEY (herida_id)
                    REFERENCES heridas(id)
                    ON DELETE SET NULL,

                CHECK (tipo_analisis IN ('rgb', 'uv'))
            );

                        CREATE TABLE IF NOT EXISTS evaluaciones_clinicas (
                id TEXT PRIMARY KEY,
                herida_id INTEGER NOT NULL REFERENCES heridas(id),
                profesional_id INTEGER NOT NULL REFERENCES usuarios(id),
                fecha_creacion TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                observaciones TEXT,
                analisis_rgb_id TEXT NOT NULL UNIQUE REFERENCES evaluaciones(id),
                analisis_uv_id TEXT NOT NULL UNIQUE REFERENCES evaluaciones(id),
                CHECK (analisis_rgb_id <> analisis_uv_id)
            );

            CREATE INDEX IF NOT EXISTS indice_evaluaciones_clinicas_herida
                ON evaluaciones_clinicas(herida_id, fecha_creacion);


            CREATE INDEX IF NOT EXISTS indice_heridas_paciente
                ON heridas(paciente_id);

            CREATE INDEX IF NOT EXISTS indice_evaluaciones_herida
                ON evaluaciones(herida_id);

            CREATE TABLE IF NOT EXISTS auditoria_admin (
                id INTEGER PRIMARY KEY,
                actor_id INTEGER NOT NULL REFERENCES usuarios(id),
                institucion_id INTEGER REFERENCES instituciones(id),
                accion TEXT NOT NULL,
                objeto_id INTEGER NOT NULL,
                fecha_creacion TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
            );
            CREATE INDEX IF NOT EXISTS indice_auditoria_institucion
                ON auditoria_admin(institucion_id, id);
            """
        )

        migraciones = {
            "pacientes": {
                "institucion_id": "INTEGER REFERENCES instituciones(id)",
                "documento": "TEXT",
                "fecha_nacimiento": "TEXT",
                "genero": "TEXT",
                "telefono": "TEXT",
            },
            "heridas": {"fecha_registro": "TEXT"},
            "instituciones": {
                "identificacion": "TEXT",
                "direccion": "TEXT",
                "telefono": "TEXT",
                "correo": "TEXT",
            },
        }
        for tabla, columnas in migraciones.items():
            presentes = {fila["name"] for fila in conexion.execute(f"PRAGMA table_info({tabla})")}
            for columna, definicion in columnas.items():
                if columna not in presentes:
                    conexion.execute(f"ALTER TABLE {tabla} ADD COLUMN {columna} {definicion}")
        conexion.execute(
            "CREATE INDEX IF NOT EXISTS indice_pacientes_institucion ON pacientes(institucion_id)"
        )
        conexion.execute(
            "CREATE INDEX IF NOT EXISTS indice_usuarios_institucion ON usuarios(institucion_id)"
        )


def crear_paciente(codigo, nombre, institucion_id, documento=None,
                   fecha_nacimiento=None, genero=None, telefono=None):
    nombre_limpio = nombre.strip() if nombre else None

    with closing(obtener_conexion()) as conexion, conexion:
        if codigo is None:
            conexion.execute("BEGIN IMMEDIATE")
            secuencia = conexion.execute(
                "SELECT seq FROM sqlite_sequence WHERE name = 'pacientes'"
            ).fetchone()
            numero = secuencia["seq"] + 1 if secuencia else 1
            while True:
                codigo_limpio = f"PAC-{numero:06d}"
                if not conexion.execute(
                    "SELECT 1 FROM pacientes WHERE codigo = ?", (codigo_limpio,)
                ).fetchone():
                    break
                numero += 1
        else:
            codigo_limpio = codigo.strip().upper()
        cursor = conexion.execute(
            """
            INSERT INTO pacientes (
                codigo, nombre, institucion_id, documento, fecha_nacimiento, genero, telefono
            )
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """,
            (codigo_limpio, nombre_limpio, institucion_id,
             documento, fecha_nacimiento, genero, telefono),
        )

        paciente_id = cursor.lastrowid

        fila = conexion.execute(
            """
            SELECT id, codigo, nombre, fecha_creacion, documento, fecha_nacimiento, genero, telefono
            FROM pacientes
            WHERE id = ?
            """,
            (paciente_id,),
        ).fetchone()

    return dict(fila)


def listar_pacientes():
    with closing(obtener_conexion()) as conexion, conexion:
        filas = conexion.execute(
            """
            SELECT id, codigo, nombre, fecha_creacion
            FROM pacientes
            ORDER BY id DESC
            """
        ).fetchall()

    return [dict(fila) for fila in filas]


def paciente_existe(paciente_id):
    with closing(obtener_conexion()) as conexion, conexion:
        fila = conexion.execute(
            """
            SELECT id
            FROM pacientes
            WHERE id = ?
            """,
            (paciente_id,),
        ).fetchone()

    return fila is not None


def crear_herida(paciente_id, ubicacion, notas, estado="activa", fecha_registro=None):
    ubicacion_limpia = ubicacion.strip()
    notas_limpias = notas.strip() if notas else None

    with closing(obtener_conexion()) as conexion, conexion:
        cursor = conexion.execute(
            """
            INSERT INTO heridas (paciente_id, ubicacion, notas, estado, fecha_registro)
            VALUES (?, ?, ?, ?, ?)
            """,
            (paciente_id, ubicacion_limpia, notas_limpias, estado, fecha_registro),
        )

        herida_id = cursor.lastrowid

        fila = conexion.execute(
            """
            SELECT
                id,
                paciente_id,
                ubicacion,
                notas,
                estado,
                fecha_registro,
                fecha_creacion
            FROM heridas
            WHERE id = ?
            """,
            (herida_id,),
        ).fetchone()

    return dict(fila)


def listar_heridas_paciente(paciente_id):
    with closing(obtener_conexion()) as conexion, conexion:
        filas = conexion.execute(
            """
            SELECT
                id,
                paciente_id,
                ubicacion,
                notas,
                estado,
                fecha_registro,
                fecha_creacion
            FROM heridas
            WHERE paciente_id = ?
            ORDER BY id DESC
            """,
            (paciente_id,),
        ).fetchall()

    return [dict(fila) for fila in filas]

def herida_existe(herida_id):
    with closing(obtener_conexion()) as conexion, conexion:
        fila = conexion.execute(
            """
            SELECT id
            FROM heridas
            WHERE id = ?
            """,
            (herida_id,),
        ).fetchone()

    return fila is not None


def registrar_evaluacion(
    id_evaluacion,
    herida_id,
    tipo_analisis,
    ruta_entrada,
    carpeta_resultados,
    metricas,
):
    metricas_json = json.dumps(
        metricas,
        ensure_ascii=False,
    )

    with closing(obtener_conexion()) as conexion, conexion:
        conexion.execute(
            """
            INSERT INTO evaluaciones (
                id,
                herida_id,
                tipo_analisis,
                ruta_entrada,
                carpeta_resultados,
                metricas_json
            )
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            (
                id_evaluacion,
                herida_id,
                tipo_analisis,
                ruta_entrada,
                carpeta_resultados,
                metricas_json,
            ),
        )


def listar_evaluaciones_herida(herida_id):
    with closing(obtener_conexion()) as conexion, conexion:
        filas = conexion.execute(
            """
            SELECT
                id,
                herida_id,
                tipo_analisis,
                fecha_creacion,
                metricas_json
            FROM evaluaciones
            WHERE herida_id = ?
            ORDER BY fecha_creacion DESC
            """,
            (herida_id,),
        ).fetchall()

    resultado = []

    for fila in filas:
        evaluacion = dict(fila)

        evaluacion["metricas"] = json.loads(
            evaluacion.pop("metricas_json")
        )

        resultado.append(evaluacion)

    return resultado

def guardar_evaluacion_clinica(
    id_clinico, herida_id, profesional_id, observaciones, rgb, uv
):
    with closing(obtener_conexion()) as conexion, conexion:
        for tipo, analisis in (("rgb", rgb), ("uv", uv)):
            conexion.execute(
                """
                INSERT INTO evaluaciones (
                    id, herida_id, tipo_analisis, ruta_entrada,
                    carpeta_resultados, metricas_json
                )
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                (
                    analisis["id"],
                    herida_id,
                    tipo,
                    str(analisis["entrada"]),
                    str(analisis["carpeta"]),
                    json.dumps(analisis["metricas"], ensure_ascii=False),
                ),
            )

        conexion.execute(
            """
            INSERT INTO evaluaciones_clinicas (
                id, herida_id, profesional_id, observaciones,
                analisis_rgb_id, analisis_uv_id
            )
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            (id_clinico, herida_id, profesional_id, observaciones, rgb["id"], uv["id"]),
        )

        fila = conexion.execute(
            """
            SELECT id, herida_id, profesional_id, fecha_creacion, observaciones,
                   analisis_rgb_id, analisis_uv_id
            FROM evaluaciones_clinicas
            WHERE id = ?
            """,
            (id_clinico,),
        ).fetchone()
        return dict(fila)


def listar_historial_clinico(herida_id):
    anteriores = listar_evaluaciones_herida(herida_id)

    with closing(obtener_conexion()) as conexion:
        filas = conexion.execute(
            """
            SELECT ec.id, ec.fecha_creacion, ec.observaciones,
                   u.nombre AS profesional,
                   rgb.id AS rgb_id, rgb.metricas_json AS rgb_metricas,
                   uv.id AS uv_id, uv.metricas_json AS uv_metricas
            FROM evaluaciones_clinicas AS ec
            JOIN usuarios AS u ON u.id = ec.profesional_id
            JOIN evaluaciones AS rgb ON rgb.id = ec.analisis_rgb_id
            JOIN evaluaciones AS uv ON uv.id = ec.analisis_uv_id
            WHERE ec.herida_id = ?
              AND rgb.herida_id = ec.herida_id AND rgb.tipo_analisis = 'rgb'
              AND uv.herida_id = ec.herida_id AND uv.tipo_analisis = 'uv'
            """,
            (herida_id,),
        ).fetchall()

    agrupadas = []
    ids_agrupados = set()

    for fila in filas:
        ids_agrupados.update((fila["rgb_id"], fila["uv_id"]))
        agrupadas.append({
            "id": fila["id"],
            "tipo_analisis": "clinica",
            "fecha_creacion": fila["fecha_creacion"],
            "profesional": fila["profesional"],
            "observaciones": fila["observaciones"],
            "rgb_id": fila["rgb_id"],
            "uv_id": fila["uv_id"],
            "metricas": {
                "rgb": json.loads(fila["rgb_metricas"]),
                "uv": json.loads(fila["uv_metricas"]),
            },
        })

    historial = agrupadas + [
        analisis for analisis in anteriores if analisis["id"] not in ids_agrupados
    ]
    return sorted(historial, key=lambda fila: fila["fecha_creacion"], reverse=True)
