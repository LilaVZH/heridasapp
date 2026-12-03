package com.heridasapp.mobile

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.heridasapp.mobile.ui.theme.*

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private suspend fun descargarVisualizacion(
    id: String,
    tipo: String,
    token: String,
    original: Boolean = false,
): Bitmap = withContext(Dispatchers.IO) {
    val archivo = if (original) "original" else when (tipo) {
        "rgb" -> "resultado_rgb.png"
        "uv" -> "resultado_uv.png"
        else -> throw IOException("Este tipo de análisis no tiene visualización.")
    }

    val url = urlApi("/api/v1/evaluaciones/$id/archivo/$archivo")
    val conexion = url.openConnection() as HttpURLConnection

    try {
        conexion.connectTimeout = 5_000
        conexion.instanceFollowRedirects = false
        conexion.useCaches = false
        conexion.readTimeout = 15_000
        conexion.setRequestProperty("Authorization", "Bearer $token")

        when (val codigo = conexion.responseCode) {
            200 -> Unit
            401 -> throw SesionNoValida()
            404 -> throw IOException("La imagen de este análisis no está disponible.")
            else -> throw IOException("El servidor respondió con HTTP $codigo.")
        }

        conexion.inputStream.use { BitmapFactory.decodeStream(it) }
            ?: throw IOException("No se pudo leer la imagen del resultado.")
    } finally {
        conexion.disconnect()
    }
}

@Composable
internal fun PantallaDetalleEvaluacion(
    id: String,
    tipo: String,
    fecha: String,
    token: String,
    onVolver: () -> Unit,
    onSesionVencida: () -> Unit,
) {
    var imagen by remember(id, token) { mutableStateOf<Bitmap?>(null) }
    var error by remember(id, token) { mutableStateOf<String?>(null) }
    var intento by remember(id, token) { mutableStateOf(0) }

    BackHandler(onBack = onVolver)

    LaunchedEffect(id, tipo, token, intento) {
        error = null
        try {
            imagen = descargarVisualizacion(id, tipo, token)
        } catch (_: SesionNoValida) {
            onSesionVencida()
        } catch (e: IOException) {
            error = e.message ?: "No se pudo cargar la visualización."
        }
    }

    Scaffold(topBar = { CabeceraMarca() }) { espacio ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(espacio)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Volver("Historial", onVolver)
            Text("Análisis ${tipo.uppercase()}", style = MaterialTheme.typography.headlineMedium)
            Text(mostrarFechaColombia(fecha))

            if (tipo == "uv") {
                AvisoExperimental()
            }

            val visualizacion = imagen
            when {
                error != null -> {
                    Text(error.orEmpty())
                    Button(onClick = { intento++ }) { Text("Reintentar") }
                }
                visualizacion != null -> Image(
                    bitmap = visualizacion.asImageBitmap(),
                    contentDescription = "Visualización del análisis ${tipo.uppercase()}",
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> Text("Cargando visualización…")
            }
        }
    }
}
@Composable
internal fun PantallaDetalleClinico(
    fecha: String,
    profesional: String,
    observaciones: String,
    rgbId: String,
    uvId: String,
    metricasRgb: JSONObject,
    metricasUv: JSONObject,
    token: String,
    onVolver: () -> Unit,
    onSesionVencida: () -> Unit,
) {
    BackHandler(onBack = onVolver)

    Scaffold(topBar = { CabeceraMarca() }) { espacio ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(espacio)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Volver("Historial", onVolver)
            Text("Evaluación clínica", style = MaterialTheme.typography.headlineMedium)
            PanelClinico(fondo = AzulClaro) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Azulejo(Simbolo.Calendario)
                    Column(Modifier.weight(1f)) {
                        Text(mostrarFechaColombia(fecha), style = MaterialTheme.typography.titleMedium)
                        Text(profesional, color = Pizarra, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            PanelClinico {
                Text("Observaciones", style = MaterialTheme.typography.titleMedium)
                Text(observaciones.ifBlank { "Sin observaciones." }, color = Pizarra)
            }
            PanelClinico {
                Insignia("RGB · Luz visible", Rosa, Coral)
                Text("Medidas de la herida", style = MaterialTheme.typography.titleMedium)
                EstadoComparabilidad(metricasRgb)
                val tieneEscala = !metricasRgb.isNull("area_cm2")
                if (!tieneEscala) Text("Medidas en centímetros no disponibles.", color = Pizarra)
                ValoresDetalle(listOf(
                    "Área" to if (tieneEscala) metricasRgb.valorConUnidad("area_cm2", "cm²")
                        else metricasRgb.valorConUnidad("area_pixeles", "px²"),
                    "Largo" to if (tieneEscala) metricasRgb.valorConUnidad("largo_cm", "cm")
                        else metricasRgb.valorConUnidad("largo_pixeles", "px"),
                    "Ancho" to if (tieneEscala) metricasRgb.valorConUnidad("ancho_cm", "cm")
                        else metricasRgb.valorConUnidad("ancho_pixeles", "px"),
                ))
                VisualizacionClinica(rgbId, "rgb", token, onSesionVencida)
            }
            PanelClinico {
                Insignia("UV · Violeta", VioletaClaro, Violeta)
                Text("Cobertura de tonos", style = MaterialTheme.typography.titleMedium)
                EstadoComparabilidad(metricasUv)
                ValoresDetalle(listOf(
                    "Rojo" to metricasUv.valorConUnidad("porcentaje_rojo", "%"),
                    "Cian" to metricasUv.valorConUnidad("porcentaje_cian", "%"),
                    "Otros" to metricasUv.valorConUnidad("porcentaje_otros", "%"),
                ))
                AvisoExperimental()
                VisualizacionClinica(uvId, "uv", token, onSesionVencida)
            }
        }
    }
}

@Composable
private fun ValoresDetalle(valores: List<Pair<String, String>>) {
    valores.forEach { (etiqueta, medida) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(etiqueta, Modifier.weight(1f), color = Pizarra)
            Text(medida, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun VisualizacionClinica(
    id: String,
    tipo: String,
    token: String,
    onSesionVencida: () -> Unit,
) {
    var imagen by remember(id, token) { mutableStateOf<Bitmap?>(null) }
    var error by remember(id, token) { mutableStateOf<String?>(null) }
    var intento by remember(id, token) { mutableStateOf(0) }
    var original by remember(id, token) { mutableStateOf(false) }

    LaunchedEffect(id, tipo, token, original, intento) {
        error = null
        imagen = null
        try {
            imagen = descargarVisualizacion(id, tipo, token, original)
        } catch (_: SesionNoValida) {
            onSesionVencida()
        } catch (e: IOException) {
            error = e.message ?: "No se pudo cargar la imagen."
        }
    }

    val etiqueta = if (tipo == "rgb") "RGB" else "UV / Violeta"
    val visualizacion = imagen
    when {
        error != null -> {
            Text(error.orEmpty())
            Button(onClick = { intento++ }) { Text("Reintentar $etiqueta") }
        }
        visualizacion != null -> Image(
            bitmap = visualizacion.asImageBitmap(),
            contentDescription = if (original) "Foto original $etiqueta" else "Resultado $etiqueta",
            modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp).clip(MaterialTheme.shapes.medium),
            contentScale = ContentScale.Fit,
        )
        else -> Text("Cargando imagen…")
    }
    OutlinedButton(onClick = { original = !original }, modifier = Modifier.fillMaxWidth()) {
        Text(if (original) "Ver resultado $etiqueta" else "Ver foto original $etiqueta")
    }
}

@Composable
private fun EstadoComparabilidad(metricas: JSONObject) {
    when (metricas.opt("no_comparable")) {
        true -> Text(
            "Foto no apta para comparar",
            color = MaterialTheme.colorScheme.error,
        )
        null, JSONObject.NULL -> Text("Sin registro de comparabilidad")
        else -> Unit
    }
}
