# HeridasApp

HeridasApp es un prototipo académico para registrar y dar seguimiento a heridas desde un celular Android. El personal de salud puede consultar pacientes de su institución, registrar heridas, guardar evaluaciones con fotografías y revisar su evolución. La aplicación Android envía las imágenes a un backend en Python, que ejecuta los modelos y guarda los resultados junto con el historial.

- **RGB con luz visible.** Segmenta la herida y usa un marcador ArUco de la familia `DICT_4X4_50`, ID `0`, para estimar el área en cm² y el largo y ancho en cm. Para obtener medidas físicas, el marcador debe verse completo y hay que indicar en la app la longitud real de su lado exterior.
- **UV o violeta.** Delimita la herida y calcula los porcentajes de cobertura roja, cian y de otros tonos dentro de esa región. Son indicadores experimentales de imagen que requieren validación clínica.
- **Seguimiento.** El historial reúne imágenes, resultados, observaciones, fecha y profesional responsable. Las gráficas reúnen las evaluaciones comparables.

## Roles

| Rol | Funciones |
| --- | --- |
| Administrador general | Registra instituciones y sus administradores, habilita o deshabilita cuentas administrativas y consulta la actividad administrativa del sistema. |
| Administrador institucional | Actualiza los datos de su institución y crea, habilita o deshabilita sus cuentas de medicina y enfermería. |
| Medicina y enfermería | Comparten los permisos para registrar y editar pacientes de su institución, crear heridas, guardar evaluaciones y consultar el historial. |

## Estructura del proyecto

| Ruta | Contenido |
| --- | --- |
| [app/android](app/android/) | App Android con Kotlin y Jetpack Compose. Abre esta carpeta como proyecto en Android Studio. |
| [app/backend](app/backend/) | API FastAPI, autenticación, SQLite y procesamiento de imágenes. |
| `notebooks/` | Notebooks del trabajo experimental con los modelos. |
| `documentacion/` | Guías, contexto y evidencias del proyecto. |
| `pruebas/` | Imágenes de prueba técnica, cuando se incluyen en la copia de trabajo. |

## Ejecutar en Windows

### 1. Prepara el entorno

Necesitas Python **3.12**, PowerShell y Android Studio con **Android SDK API 37**, **Platform-Tools** y un emulador. El APK admite dispositivos desde Android 8.0 (API 26). Ejecuta los comandos de Python desde la raíz del proyecto, donde están este README y la carpeta `app`.

En una copia nueva, crea el entorno e instala las dependencias del [backend](app/backend/requirements.txt). Si ya tienes `.venv` con las dependencias, puedes reutilizarlo.

```powershell
py -3.12 -m venv .venv
& .\.venv\Scripts\python.exe -m pip install -r .\app\backend\requirements.txt
```

### 2. Coloca los tres pesos

El backend necesita los pesos entrenados para arrancar. Solicita al equipo los tres archivos si tu copia no los trae. Las rutas siguientes son relativas a la raíz del proyecto. Si los guardas fuera del repositorio, configura `HERIDASAPP_RAIZ_MODELOS` en PowerShell con la ruta a esa carpeta y conserva la misma estructura de subcarpetas.

```text
modelos/unet_fuseg_resnet18_v2.pth
HeridasApp_Dataset_UV_Hibrido_v1/resultados_unet_uv_herida/unet_resnet18_uv_best.pth
HeridasApp_Dataset_UV_Hibrido_v1/resultados_unet_uv_colores_v2/unet_uv_colores_best.pth
```

Para ejecutar la aplicación basta con copiar los pesos. Los conjuntos de entrenamiento completos se usan en el trabajo experimental. Las rutas que utiliza el backend están en [config.py](app/backend/config.py).

### 3. Crea una cuenta y enciende el backend

Abre PowerShell en la raíz. Este bloque define una carpeta de datos local fuera del repositorio y genera una clave de sesión para esa ventana. Repite el bloque al abrir una nueva terminal para arrancar el servidor. Si quieres consultar una base existente, indica en `HERIDASAPP_DIRECTORIO_DATOS` la carpeta que contiene su `heridasapp.db`.

```powershell
$env:HERIDASAPP_DIRECTORIO_DATOS = Join-Path $env:LOCALAPPDATA 'HeridasApp\datos-locales'
$env:HERIDASAPP_CLAVE_SESION = (& .\.venv\Scripts\python.exe -c "import secrets; print(secrets.token_hex(32))")
```

**Solo la primera vez para esa base**, crea el administrador general. El comando pide un correo, un nombre y una contraseña de al menos 12 caracteres.

```powershell
& .\.venv\Scripts\python.exe -m app.backend.crear_admin_sistema
```

En la misma ventana, inicia el servidor y déjalo abierto.

```powershell
& .\.venv\Scripts\python.exe -m uvicorn app.backend.main:app --host 127.0.0.1 --port 8000
```

Abre [el estado del servidor local](http://127.0.0.1:8000/health). Debe aparecer `"estado":"ok"` y `"modelos_cargados":true`. La documentación interactiva de la API está en [Swagger](http://127.0.0.1:8000/docs). Para apagar el backend, pulsa **Ctrl+C** en su ventana.

### 4. Abre la app en Android Studio

1. En Android Studio, abre `app/android` y espera la sincronización de Gradle.
2. Inicia un emulador desde **Device Manager**. Como alternativa, conecta un celular Android por USB, activa **Depuración USB** y acepta la autorización en el teléfono.
3. En otra ventana de PowerShell, conecta el puerto del dispositivo al servidor del computador. En el ejemplo, el SDK de Android está en `C:\Android`. Ajusta `$adb` a la ubicación de tu SDK si usas otra.

   ```powershell
   $adb = 'C:\Android\platform-tools\adb.exe'
   & $adb devices
   & $adb -e reverse tcp:8000 tcp:8000
   ```

   Para un celular por USB, reemplaza `-e` por `-s ID_DEL_CELULAR`, usando el identificador que aparece en `adb devices`.

4. Selecciona ese dispositivo y la variante **debug**, pulsa **Run ▶** y entra con la cuenta que creaste. Si reinicias el emulador o vuelves a conectar el teléfono, ejecuta de nuevo el comando `reverse`.

### 5. Haz una prueba completa

1. Entra como administrador general y crea una institución ficticia. Desde la ficha de esa institución, registra a su administrador.
2. Cierra sesión, entra como administrador institucional y crea una cuenta de medicina y otra de enfermería.
3. Entra con la cuenta clínica. Crea un paciente ficticio, abre su ficha y registra una herida.
4. En el historial de la herida, toca **Nueva evaluación**. Carga una foto RGB con el ArUco visible y una imagen UV o violeta de prueba. Indica el lado exterior del marcador en centímetros, agrega una observación y guarda.
5. Abre el detalle y comprueba las fotos, las medidas, los porcentajes y el profesional responsable. Entra con la otra cuenta clínica de la misma institución y revisa que ambas puedan consultar el historial.

## Usar un APK fuera del equipo de desarrollo

La variante `release` usa la dirección de `HERIDASAPP_API_URL`. Configúrala con el origen HTTPS del backend, sin `/health` ni rutas adicionales. Genera el APK firmado desde **Build → Generate Signed App Bundle or APK** de Android Studio. Para actualizar una instalación previa, conserva la misma clave de firma. Si usas un túnel temporal y cambia la URL, vuelve a compilar con la nueva dirección. Un despliegue con una dirección HTTPS estable permite seguir usando el APK tras reiniciar el servidor.

## Preparar la publicación en GitHub

Publica el código y la documentación revisada. Mantén fuera las fotos clínicas, los datasets, SQLite, `app/backend/datos*/`, los respaldos, los pesos `.pth` sin permiso de redistribución, `.venv`, `local.properties`, los APK de prueba y las claves de firma. Sustituye cualquier URL personal o de demostración en `app/android/gradle.properties` por `https://sin-configurar.invalid` antes de publicar.

Para preparar el primer commit, selecciona los archivos de forma explícita. Si todavía no has inicializado Git, ejecuta `git init -b main` una sola vez desde la raíz. Luego revisa estos archivos:

```powershell
git add -- README.md
git add -- ':(glob)app/backend/*.py' app/backend/requirements.txt app/backend/Caddyfile.example
git add -- app/android/.gitignore app/android/build.gradle.kts app/android/settings.gradle.kts app/android/gradle.properties app/android/gradlew app/android/gradlew.bat app/android/gradle app/android/app/.gitignore app/android/app/build.gradle.kts app/android/app/src
git diff --cached --name-only
```

Revisa la lista antes del commit. Si vas a incluir notebooks, revisa también sus salidas guardadas, que pueden contener fotografías o rutas locales. Después crea el repositorio en GitHub y usa la dirección que GitHub te dé para enlazar y subir tu copia.

