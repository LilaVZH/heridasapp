package com.heridasapp.mobile

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import com.heridasapp.mobile.ui.theme.*

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class Evaluacion(
    val id: String,
    val tipo: String,
    val fecha: String,
    val metricas: JSONObject,
    val profesional: String,
    val observaciones: String,
    val rgbId: String,
    val uvId: String,
)

private suspend fun cargarHistorial(heridaId: Int, token: String): List<Evaluacion> =
    withContext(Dispatchers.IO) {
        val url = urlApi("/api/v1/heridas/$heridaId/historial")
        val conexion = url.openConnection() as HttpURLConnection

        try {
            conexion.connectTimeout = 5_000
            conexion.readTimeout = 10_000
            conexion.setRequestProperty("Authorization", "Bearer $token")

            when (val codigo = conexion.responseCode) {
                200 -> Unit
                401 -> throw SesionNoValida()
                404 -> throw IOException("No se encontró la herida.")
                else -> throw IOException("El servidor respondió con HTTP $codigo.")
            }

            val cuerpo = conexion.inputStream.bufferedReader().use { it.readText() }
            val lista = JSONArray(cuerpo)
            List(lista.length()) { indice ->
                val fila = lista.getJSONObject(indice)
                Evaluacion(
                    id = fila.getString("id"),
                    tipo = fila.getString("tipo_analisis"),
                    fecha = fila.getString("fecha_creacion"),
                    metricas = fila.getJSONObject("metricas"),
                    profesional = fila.optString("profesional", ""),
                    observaciones = if (fila.isNull("observaciones")) "" else
                        fila.getString("observaciones"),
                    rgbId = fila.optString("rgb_id", ""),
                    uvId = fila.optString("uv_id", ""),
                )
            }
        } finally {
            conexion.disconnect()
        }
    }

internal fun JSONObject.valorConUnidad(clave: String, unidad: String): String =
    if (isNull(clave)) "Sin dato" else "${getString(clave)} $unidad"

@Composable
internal fun PantallaHistorial(
    heridaId: Int,
    ubicacion: String,
    token: String,
    onVolver: () -> Unit,
    onSesionVencida: () -> Unit,
) {
    var evaluaciones by remember(heridaId, token) {
        mutableStateOf<List<Evaluacion>>(emptyList())
    }
    var cargando by remember(heridaId, token) { mutableStateOf(true) }
    var error by remember(heridaId, token) { mutableStateOf<String?>(null) }
    var intento by remember(heridaId, token) { mutableStateOf(0) }
    var viendoEvolucion by remember(heridaId, token) {
        mutableStateOf(false)
    }

    if (viendoEvolucion) {
        PantallaSeguimiento(
            ubicacion = ubicacion,
            evaluaciones = evaluaciones,
            onVolver = { viendoEvolucion = false },
        )
        return
    }

    var creandoEvaluacion by remember(heridaId, token) {
        mutableStateOf(false)
    }

    if (creandoEvaluacion) {
        PantallaNuevaEvaluacion(
            heridaId = heridaId,
            ubicacion = ubicacion,
            token = token,
            onVolver = { creandoEvaluacion = false },
            onGuardado = { creandoEvaluacion = false },
            onSesionVencida = onSesionVencida,
        )
        return
    }

    var evaluacionSeleccionada by remember(heridaId, token) {
        mutableStateOf<Evaluacion?>(null)
    }

    val seleccionada = evaluacionSeleccionada
    if (seleccionada != null) {
        if (seleccionada.tipo == "clinica") {
            PantallaDetalleClinico(
                fecha = seleccionada.fecha,
                profesional = seleccionada.profesional,
                observaciones = seleccionada.observaciones,
                rgbId = seleccionada.rgbId,
                uvId = seleccionada.uvId,
                metricasRgb = seleccionada.metricas.getJSONObject("rgb"),
                metricasUv = seleccionada.metricas.getJSONObject("uv"),
                token = token,
                onVolver = { evaluacionSeleccionada = null },
                onSesionVencida = onSesionVencida,
            )
            return
        }
        PantallaDetalleEvaluacion(
            id = seleccionada.id,
            tipo = seleccionada.tipo,
            fecha = seleccionada.fecha,
            token = token,
            onVolver = { evaluacionSeleccionada = null },
            onSesionVencida = onSesionVencida,
        )
        return
    }



    BackHandler(onBack = onVolver)

    LaunchedEffect(heridaId, token, intento) {
        cargando = true
        error = null
        try {
            evaluaciones = cargarHistorial(heridaId, token)
        } catch (_: SesionNoValida) {
            onSesionVencida()
        } catch (e: IOException) {
            error = e.message ?: "No se pudo cargar el historial."
        } catch (_: JSONException) {
            error = "El servidor devolvió un formato inesperado."
        } finally {
            cargando = false
        }
    }

    Scaffold(topBar = { CabeceraMarca() }) { espacio ->
        Column(
            modifier = Modifier.fillMaxSize().padding(espacio).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Volver("Heridas", onVolver)
            Text("Historial clínico", style = MaterialTheme.typography.headlineMedium)
            PanelClinico(fondo = AzulClaro) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Azulejo(Simbolo.Herida)
                    Column {
                        Text(ubicacion, style = MaterialTheme.typography.titleMedium)
                        if (!cargando && error == null) Text(
                            "${evaluaciones.size} ${if (evaluaciones.size == 1) "evaluación" else "evaluaciones"}",
                            color = Pizarra,
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { creandoEvaluacion = true }, modifier = Modifier.weight(1.2f)) {
                    Text("Nueva evaluación")
                }
                OutlinedButton(
                    onClick = { viendoEvolucion = true },
                    enabled = !cargando && error == null,
                    modifier = Modifier.weight(1f),
                ) { Text("Ver evolución") }
            }

            when {
                cargando -> Text("Cargando historial…")
                error != null -> {
                    Text(error.orEmpty())
                    Button(onClick = { intento++ }) { Text("Reintentar") }
                }
                evaluaciones.isEmpty() -> Text("Esta herida todavía no tiene evaluaciones.")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(evaluaciones, key = { it.id }) { evaluacion ->
                        FilaClinica(
                            titulo = mostrarFechaColombia(evaluacion.fecha),
                            subtitulo = if (evaluacion.tipo == "clinica") "Evaluación clínica"
                                else "Análisis ${evaluacion.tipo.uppercase()}",
                            simbolo = Simbolo.Calendario,
                            onClick = { evaluacionSeleccionada = evaluacion },
                            fondoIcono = if (evaluacion.tipo == "uv") VioletaClaro else Rosa,
                            colorIcono = if (evaluacion.tipo == "uv") Violeta else Coral,
                        ) {
                                val datos = evaluacion.metricas
                                when (evaluacion.tipo) {
                                    "clinica" -> {
                                        Text(evaluacion.profesional, color = Pizarra, style = MaterialTheme.typography.bodySmall)
                                        val rgb = datos.getJSONObject("rgb")
                                        val uv = datos.getJSONObject("uv")
                                        Text("Área RGB: ${rgb.valorConUnidad("area_cm2", "cm²")}")
                                        Text("Cobertura roja: ${uv.valorConUnidad("porcentaje_rojo", "%")}")
                                        Text("Cobertura cian: ${uv.valorConUnidad("porcentaje_cian", "%")}")
                                        Text("Indicador experimental, no diagnóstico")
                                    }
                                    "rgb" -> {
                                        Text("Área: ${datos.valorConUnidad("area_cm2", "cm²")}")
                                        Text("Largo: ${datos.valorConUnidad("largo_cm", "cm")}")
                                        Text("Ancho: ${datos.valorConUnidad("ancho_cm", "cm")}")
                                    }
                                    "uv" -> {
                                        Text("Cobertura roja: ${datos.valorConUnidad("porcentaje_rojo", "%")}")
                                        Text("Cobertura cian: ${datos.valorConUnidad("porcentaje_cian", "%")}")
                                        Text("Indicador experimental, no diagnóstico")
                                    }
                                }
                        }
                    }
                }
            }
        }
    }
}
