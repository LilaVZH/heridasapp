package com.heridasapp.mobile

import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.foundation.layout.size
import com.heridasapp.mobile.ui.theme.*

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import android.content.ActivityNotFoundException
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.ui.Alignment

private suspend fun enviarEvaluacion(
    archivos: ContentResolver,
    heridaId: Int,
    token: String,
    rgb: Uri,
    uv: Uri,
    observaciones: String,
    ladoCm: Double,
    rgbNoComparable: Boolean,
    uvNoComparable: Boolean,
    solicitudId: String,
    alProgresar: (Int?) -> Unit,
) = withContext(Dispatchers.IO) {
    val url = urlApi(
        "/api/v1/heridas/$heridaId/evaluaciones-clinicas"
    )
    val conexion = url.openConnection() as HttpURLConnection
    val limite = UUID.randomUUID().toString()
    fun tamano(uri: Uri): Long? = archivos.query(
        uri, arrayOf(OpenableColumns.SIZE), null, null, null,
    )?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0).takeIf { it > 0 }
        else null
    }
    val tamanos = listOf(tamano(rgb), tamano(uv))
    val limiteFoto = 20L * 1024 * 1024
    if (tamanos.any { it != null && it > limiteFoto }) {
        throw IOException("Una de las fotos supera el límite de 20 MB.")
    }
    val total = tamanos.filterNotNull().takeIf { it.size == 2 }?.sum()
    var enviados = 0L
    var ultimoPorcentaje = 0

    try {
        conexion.requestMethod = "POST"
        conexion.connectTimeout = 5_000
        conexion.readTimeout = 180_000
        conexion.doOutput = true
        conexion.instanceFollowRedirects = false
        conexion.setChunkedStreamingMode(16_384)
        conexion.setRequestProperty("Authorization", "Bearer $token")
        conexion.setRequestProperty("Content-Type", "multipart/form-data; boundary=$limite")

        conexion.outputStream.use { salida ->
            fun escribir(texto: String) {
                salida.write(texto.toByteArray(Charsets.UTF_8))
            }

            fun campo(nombre: String, valor: String) {
                escribir("--$limite\r\n")
                escribir("Content-Disposition: form-data; name=\"$nombre\"\r\n")
                escribir("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
                escribir("$valor\r\n")
            }

            suspend fun foto(nombre: String, uri: Uri) {
                escribir("--$limite\r\n")
                escribir("Content-Disposition: form-data; name=\"$nombre\"; filename=\"$nombre\"\r\n")
                escribir("Content-Type: application/octet-stream\r\n\r\n")

                val entrada = archivos.openInputStream(uri)
                    ?: throw IOException("No se pudo abrir una de las fotos.")
                entrada.use {
                    val buffer = ByteArray(16_384)
                    var bytesFoto = 0L
                    while (true) {
                        val cantidad = it.read(buffer)
                        if (cantidad < 0) break
                        bytesFoto += cantidad
                        if (bytesFoto > limiteFoto) {
                            throw IOException("Una de las fotos supera el límite de 20 MB.")
                        }
                        salida.write(buffer, 0, cantidad)
                        enviados += cantidad
                        if (total != null) {
                            val porcentaje = (100L * enviados / total).toInt().coerceIn(0, 99)
                            if (porcentaje >= ultimoPorcentaje + 5) {
                                ultimoPorcentaje = porcentaje
                                withContext(Dispatchers.Main) { alProgresar(porcentaje) }
                            }
                        }
                    }
                }
                escribir("\r\n")
            }

            campo("observaciones", observaciones)
            campo("lado_marcador_cm", ladoCm.toString())
            campo("rgb_no_comparable", rgbNoComparable.toString())
            campo("uv_no_comparable", uvNoComparable.toString())
            campo("solicitud_id", solicitudId)
            foto("imagen_rgb", rgb)
            foto("imagen_uv", uv)
            escribir("--$limite--\r\n")
        }
        withContext(Dispatchers.Main) { alProgresar(100) }

        val codigo = conexion.responseCode
        if (codigo == 401) throw SesionNoValida()
        if (codigo != 201) {
            val cuerpo = conexion.errorStream?.bufferedReader()?.use { it.readText() }
            val detalle = cuerpo?.let {
                runCatching { JSONObject(it).opt("detail") as? String }.getOrNull()
            }
            throw IOException(detalle ?: "El servidor respondió con HTTP $codigo.")
        }
    } finally {
        conexion.disconnect()
    }
}

@Composable
internal fun PantallaNuevaEvaluacion(
    heridaId: Int,
    ubicacion: String,
    token: String,
    onVolver: () -> Unit,
    onGuardado: () -> Unit,
    onSesionVencida: () -> Unit,
) {
    val contexto = LocalContext.current
    val archivos = contexto.contentResolver
    val tareas = rememberCoroutineScope()
    var rgb by remember { mutableStateOf<Uri?>(null) }
    var uv by remember { mutableStateOf<Uri?>(null) }
    var rgbNoComparable by remember(rgb) { mutableStateOf(false) }
    var uvNoComparable by remember(uv) { mutableStateOf(false) }
    var observaciones by remember { mutableStateOf("") }
    var lado by remember { mutableStateOf("2.0") }
    var guardando by remember { mutableStateOf(false) }
    var progreso by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val elegirRgb = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) rgb = it
    }
    val elegirUv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) uv = it
    }
    var capturaPendiente by remember { mutableStateOf<Uri?>(null) }
    var capturaEsUv by remember { mutableStateOf(false) }

    val tomarFoto = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { guardada ->
        val uri = capturaPendiente
        if (guardada && uri != null) {
            if (capturaEsUv) uv = uri else rgb = uri
        }
        capturaPendiente = null
    }

    fun abrirCamara(esUv: Boolean) {
        error = null
        try {
            val carpeta = File(contexto.cacheDir, "capturas")
            carpeta.mkdirs()
            val archivo = File.createTempFile("foto_", ".jpg", carpeta)
            val uri = FileProvider.getUriForFile(
                contexto, "${contexto.packageName}.capturas", archivo
            )
            capturaPendiente = uri
            capturaEsUv = esUv
            tomarFoto.launch(uri)
        } catch (_: ActivityNotFoundException) {
            capturaPendiente = null
            error = "No hay una app de cámara disponible. Puedes elegir una foto."
        } catch (_: IOException) {
            capturaPendiente = null
            error = "No se pudo preparar el archivo para la cámara."
        }
    }

    BackHandler { if (!guardando) onVolver() }

    val ladoCm = lado.replace(',', '.').toDoubleOrNull()
    val marcadorValido = ladoCm != null && ladoCm.isFinite() && ladoCm > 0
    val solicitudId = remember(heridaId, rgb, uv, observaciones, lado, rgbNoComparable, uvNoComparable) {
        UUID.randomUUID().toString()
    }

    Scaffold(topBar = { CabeceraMarca() }) { espacio ->
        Column(
            modifier = Modifier.fillMaxSize().padding(espacio)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Nueva evaluación clínica", style = MaterialTheme.typography.headlineMedium)
            PanelClinico(fondo = AzulClaro) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Azulejo(Simbolo.Herida)
                    Column {
                        Text("Herida seleccionada", style = MaterialTheme.typography.labelMedium, color = Azul)
                        Text(ubicacion, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            CapturaClinica(
                "Foto RGB", "Encuadra la herida completa y deja visible el ArUco.",
                rgb, !guardando, rgbNoComparable, { rgbNoComparable = it },
                { abrirCamara(false) }, { elegirRgb.launch(arrayOf("image/jpeg", "image/png")) },
            )
            CapturaClinica(
                "Foto UV / violeta", "Usa la iluminación del proyecto y encuadra la herida completa.",
                uv, !guardando, uvNoComparable, { uvNoComparable = it },
                { abrirCamara(true) }, { elegirUv.launch(arrayOf("image/jpeg", "image/png")) },
                esUv = true,
            )

            PanelClinico {
            Text("Observaciones", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = observaciones,
                keyboardOptions = KeyboardOptions(hintLocales = LocaleList("es-CO")),
                onValueChange = { if (it.length <= 500) observaciones = it },
                label = { Text("Observaciones (opcional)") },
                supportingText = { Text("${observaciones.length}/500") },
                enabled = !guardando,
                modifier = Modifier.fillMaxWidth(),
            )
            }

            PanelClinico {
            OutlinedTextField(
                value = lado,
                onValueChange = { lado = it },
                label = { Text("Lado exterior del ArUco (cm)") },
                singleLine = true,
                enabled = !guardando,
                isError = !marcadorValido,
                modifier = Modifier.fillMaxWidth(),
            )
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (guardando) {
                val avance = progreso
                if (avance != null && avance < 100) {
                    LinearProgressIndicator(progress = { avance / 100f })
                    Text("Enviando fotos… $avance %")
                } else {
                    CircularProgressIndicator()
                    Text(if (avance == 100) "Analizando las fotos…" else "Enviando fotos…")
                }
            }

            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = !guardando && rgb != null && uv != null && marcadorValido,
                onClick = {
                    val fotoRgb = rgb ?: return@Button
                    val fotoUv = uv ?: return@Button
                    val medida = ladoCm ?: return@Button
                    guardando = true
                    error = null
                    progreso = null

                    tareas.launch {
                        try {
                            enviarEvaluacion(
                                archivos, heridaId, token, fotoRgb, fotoUv,
                                observaciones, medida,
                                rgbNoComparable, uvNoComparable, solicitudId,
                            ) { progreso = it }
                            onGuardado()
                        } catch (_: SesionNoValida) {
                            onSesionVencida()
                        } catch (e: IOException) {
                            error = e.message ?: "No se pudo confirmar el guardado."
                        } catch (_: SecurityException) {
                            error = "Vuelve a seleccionar las fotos para poder leerlas."
                        } finally {
                            guardando = false
                        }
                    }
                },
            ) {
                Text("Guardar evaluación")
            }

            TextButton(enabled = !guardando, onClick = onVolver) {
                Text("Cancelar")
            }
        }
    }
}

@Composable
private fun CapturaClinica(
    titulo: String,
    guia: String,
    foto: Uri?,
    habilitada: Boolean,
    noComparable: Boolean,
    onComprobar: (Boolean) -> Unit,
    onCamara: () -> Unit,
    onGaleria: () -> Unit,
    esUv: Boolean = false,
) {
    val fondo = if (esUv) VioletaClaro else Rosa
    val tono = if (esUv) Violeta else Coral
    PanelClinico {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Azulejo(Simbolo.Camara, fondo, tono)
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                Text(guia, color = Pizarra, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (foto != null) VistaPreviaFoto(foto, titulo)
        else Insignia("Foto requerida", fondo, tono)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCamara, enabled = habilitada, modifier = Modifier.weight(1f)) {
                Icono(Simbolo.Camara, tono, Modifier.size(18.dp))
                Text(if (foto == null) "Capturar" else "Repetir", Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = onGaleria, enabled = habilitada, modifier = Modifier.weight(1f)) {
                Icono(Simbolo.Foto, tono, Modifier.size(18.dp))
                Text("Galería", Modifier.padding(start = 6.dp))
            }
        }
        if (foto != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = noComparable, onCheckedChange = onComprobar, enabled = habilitada)
                Text("Foto no apta para comparar", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
