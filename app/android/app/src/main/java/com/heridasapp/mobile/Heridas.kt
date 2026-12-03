package com.heridasapp.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import com.heridasapp.mobile.ui.theme.*
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private data class Herida(val id: Int, val ubicacion: String, val estado: String,
                          val fecha: String, val notas: String)

private suspend fun cargarHeridas(pacienteId: Int, token: String): List<Herida> =
    withContext(Dispatchers.IO) {
        val url = urlApi("/api/v1/pacientes/$pacienteId/heridas")
        val conexion = url.openConnection() as HttpURLConnection

        try {
            conexion.connectTimeout = 5_000
            conexion.readTimeout = 10_000
            conexion.setRequestProperty("Authorization", "Bearer $token")

            when (val codigo = conexion.responseCode) {
                200 -> Unit
                401 -> throw SesionNoValida()
                404 -> throw IOException("No se encontró el paciente.")
                else -> throw IOException("El servidor respondió con HTTP $codigo.")
            }

            val cuerpo = conexion.inputStream.bufferedReader().use { it.readText() }
            val lista = JSONArray(cuerpo)
            List(lista.length()) { indice ->
                val herida = lista.getJSONObject(indice)
                Herida(
                    id = herida.getInt("id"),
                    ubicacion = herida.optString("ubicacion", "Sin ubicación"),
                    estado = herida.getString("estado"),
                    fecha = herida.textoOpcional("fecha_registro")
                        .takeIf { it.isNotBlank() }?.let(::mostrarFechaCalendario)
                        ?: mostrarFechaColombia(herida.getString("fecha_creacion")),
                    notas = herida.textoOpcional("notas"),
                )
            }
        } finally {
            conexion.disconnect()
        }
    }

@Composable
internal fun PantallaHeridas(
    pacienteId: Int,
    pacienteCodigo: String,
    token: String,
    onVolver: () -> Unit,
    onSesionVencida: () -> Unit,
    paciente: JSONObject,
    onEditarPaciente: () -> Unit,
) {
    var heridas by remember(pacienteId) { mutableStateOf<List<Herida>>(emptyList()) }
    var cargando by remember(pacienteId) { mutableStateOf(true) }
    var error by remember(pacienteId) { mutableStateOf<String?>(null) }
    var intento by remember(pacienteId) { mutableStateOf(0) }
    var creandoHerida by remember(pacienteId) { mutableStateOf(false) }

    if (creandoHerida) {
        Formulario(
            titulo = "Nueva herida",
            contexto = paciente.textoOpcional("nombre").ifBlank { pacienteCodigo },
            campos = listOf(
                CampoFormulario("ubicacion", "Ubicación anatómica", requerido = true),
                CampoFormulario("fecha_registro", "Fecha de registro",
                    hoyCalendario().toString(), requerido = true, esFecha = true),
                CampoFormulario("estado", "Estado", "activa", requerido = true, opciones = listOf(
                    "activa" to "Activa", "en seguimiento" to "En seguimiento",
                    "cicatrizacion" to "Cicatrización", "cerrada" to "Cerrada",
                )),
                CampoFormulario("notas", "Descripción breve", maximo = 1000, multilinea = true),
            ),
            onVolver = { creandoHerida = false },
            onGuardado = { creandoHerida = false },
            onSesionVencida = onSesionVencida,
        ) { datos ->
            val estado = datos.getValue("estado").trim().lowercase()
            require(estado in listOf("activa", "en seguimiento", "cicatrizacion", "cerrada")) {
                "Escribe activa, en seguimiento, cicatrizacion o cerrada."
            }
            val cuerpo = JSONObject()
                .put("ubicacion", datos.getValue("ubicacion").trim())
                .put("estado", estado)
                .put("notas", datos.getValue("notas").trim())
            fechaFormulario(datos.getValue("fecha_registro"))?.let {
                cuerpo.put("fecha_registro", it)
            }
            consultarApi("/api/v1/pacientes/$pacienteId/heridas", token, "POST", cuerpo)
        }
        return
    }

    var heridaSeleccionada by remember(pacienteId, token) {
        mutableStateOf<Herida?>(null)
    }

    val seleccionada = heridaSeleccionada
    if (seleccionada != null) {
        PantallaHistorial(
            heridaId = seleccionada.id,
            ubicacion = seleccionada.ubicacion,
            token = token,
            onVolver = { heridaSeleccionada = null },
            onSesionVencida = onSesionVencida,
        )
        return
    }


    BackHandler(onBack = onVolver)

    LaunchedEffect(pacienteId, token, intento) {
        cargando = true
        error = null
        try {
            heridas = cargarHeridas(pacienteId, token)
        } catch (_: SesionNoValida) {
            onSesionVencida()
        } catch (e: IOException) {
            error = e.message ?: "No se pudieron cargar las heridas."
        } catch (_: JSONException) {
            error = "El servidor devolvió un formato inesperado."
        } finally {
            cargando = false
        }
    }

    Scaffold(topBar = { CabeceraMarca() }) { espacio ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(espacio).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Volver("Pacientes", onVolver)
                Text("Detalle del paciente", style = MaterialTheme.typography.headlineMedium)
            }
            item {
                PanelClinico {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Azulejo(Simbolo.Persona, Rosa, Coral)
                        Column(Modifier.weight(1f)) {
                            Text(paciente.textoOpcional("nombre").ifBlank { pacienteCodigo },
                                style = MaterialTheme.typography.titleLarge)
                            Text(pacienteCodigo, color = Pizarra, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    listOf("documento" to "Documento", "fecha_nacimiento" to "Nacimiento",
                        "genero" to "Género", "telefono" to "Teléfono").forEach { (campo, etiqueta) ->
                        val valor = paciente.textoOpcional(campo)
                        val visible = if (campo == "fecha_nacimiento") mostrarFechaCalendario(valor) else valor
                        if (visible.isNotBlank()) Text("$etiqueta: $visible", color = Pizarra)
                    }
                    TextButton(onClick = onEditarPaciente) { Text("Editar perfil") }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Heridas registradas", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Button(onClick = { creandoHerida = true }) { Text("+ Nueva herida") }
                }
            }

            when {
                cargando -> item { Text("Cargando heridas…") }
                error != null -> item {
                    Text(error.orEmpty())
                    Button(onClick = { intento++ }) { Text("Reintentar") }
                }
                heridas.isEmpty() -> item { PanelClinico { Text("Este paciente todavía no tiene heridas registradas.") } }
                else -> items(heridas, key = { it.id }) { herida ->
                    val (etiqueta, fondo, tono) = when (herida.estado) {
                        "activa" -> Triple("Activa", Rosa, Coral)
                        "en seguimiento" -> Triple("En seguimiento", VerdeClaro, Verde)
                        "cicatrizacion" -> Triple("Cicatrización", AzulClaro, Azul)
                        "cerrada" -> Triple("Cerrada", AzulClaro, Pizarra)
                        else -> Triple(herida.estado, AzulClaro, Azul)
                    }
                    FilaClinica(herida.ubicacion, herida.fecha, Simbolo.Herida,
                        { heridaSeleccionada = herida }, fondo, tono) {
                        Insignia(etiqueta, fondo, tono)
                        if (herida.notas.isNotBlank()) Text(herida.notas,
                            color = Pizarra, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
